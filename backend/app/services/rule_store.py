from __future__ import annotations

import json
import logging
import secrets
from typing import Any
from urllib.parse import quote

import httpx

from ..config import Settings
from ..core.firebase import SCOPE_FIRESTORE, FirebaseTokenProvider
from ..core.normalize import clean_text
from ..storage.repository import Repository

logger = logging.getLogger(__name__)

ENDPOINT = (
    "https://firestore.googleapis.com/v1/projects/{project_id}/databases/{database_id}/documents/{collection}"
)


class RuleStoreError(RuntimeError):
    """Alert rules could not be read from or written to Firestore."""


class FirestoreRuleStore:
    """Copy of the alert rules in Firestore, for hosts that wipe the disk at every restart.

    The rules (with the phone's push token) live in a server-only collection: firestore.rules
    denies it to every client. SQLite stays the working copy; it is filled again at start-up.
    """

    def __init__(
        self,
        settings: Settings,
        repository: Repository,
        *,
        client: httpx.AsyncClient | None = None,
        token_provider: Any = None,
    ):
        self._settings = settings
        self._repository = repository
        self._client = client or httpx.AsyncClient(timeout=settings.http_timeout_seconds)
        self._owns_client = client is None
        self._provider = token_provider or FirebaseTokenProvider(
            scope=SCOPE_FIRESTORE,
            credentials_file=settings.firebase_credentials_file,
            credentials_json=settings.firebase_credentials_json_value,
            project_id=settings.firebase_project_id,
        )
        self.ready = False

    @staticmethod
    def new_id() -> int:
        """Random id (fits the app's Int): a restart must never hand out an id already used."""
        return secrets.randbelow(2**31 - 1) + 1

    async def _request(self, method: str, path: str = "", **kwargs: Any) -> httpx.Response:
        try:
            token = await self._provider.get_access_token()
        except Exception as exc:
            raise RuleStoreError(f"Firestore authentication failed: {type(exc).__name__}") from exc
        project_id = clean_text(getattr(self._provider, "project_id", "")) or self._settings.firebase_project_id
        if not project_id:
            raise RuleStoreError("Firebase project_id is not configured")
        base = ENDPOINT.format(
            project_id=project_id,
            database_id=quote(self._settings.firestore_database_id, safe="()"),
            collection=self._settings.alert_rules_collection,
        )
        try:
            response = await self._client.request(
                method, base + path, headers={"Authorization": f"Bearer {token}"}, **kwargs
            )
        except httpx.HTTPError as exc:
            raise RuleStoreError(f"Firestore network error: {type(exc).__name__}") from exc
        if not (200 <= response.status_code < 300):
            raise RuleStoreError(f"Firestore HTTP {response.status_code}")
        return response

    async def restore(self) -> int:
        """Load every rule into SQLite. Nothing is written locally unless all pages were read."""
        rules: list[dict[str, Any]] = []
        page_token = ""
        while True:
            params = {"pageSize": "300", **({"pageToken": page_token} if page_token else {})}
            payload = (await self._request("GET", params=params)).json()
            for document in payload.get("documents") or []:
                try:
                    rules.append(json.loads(document["fields"]["rule"]["stringValue"]))
                except (KeyError, TypeError, ValueError):
                    logger.warning("alert_rule_unreadable", extra={"event": "alert_rule_unreadable"})
            page_token = payload.get("nextPageToken") or ""
            if not page_token:
                break
        for rule in rules:
            self._repository.put_alert(int(rule["id"]), rule)
        self.ready = True
        logger.info("alert_rules_restored", extra={"event": "alert_rules_restored", "count": len(rules)})
        return len(rules)

    async def save(self, rule: dict[str, Any]) -> None:
        fields = {
            "rule": {"stringValue": json.dumps(rule, ensure_ascii=False)},
            "userId": {"stringValue": clean_text(rule.get("user_id"))},
        }
        await self._request("PATCH", f"/{int(rule['id'])}", json={"fields": fields})

    async def delete(self, alert_id: int) -> None:
        await self._request("DELETE", f"/{int(alert_id)}")

    async def aclose(self) -> None:
        if self._owns_client:
            await self._client.aclose()
