from __future__ import annotations

import logging
import time
from typing import Any
from urllib.parse import quote

import httpx

from ..config import Settings
from ..core.firebase import SCOPE_CLOUD_PLATFORM, FirebaseTokenProvider
from ..core.normalize import clean_text
from ..storage.repository import Repository
from .billing import BillingService
from .entitlements import EntitlementService
from .browsers import AlertBrowsers
from .followed import FollowedAdverts
from .rule_store import FirestoreRuleStore

logger = logging.getLogger(__name__)

FIRESTORE_API = "https://firestore.googleapis.com/v1"
IDENTITY_API = "https://identitytoolkit.googleapis.com/v1"
PAGE_SIZE = 300


class AccountDeletionError(RuntimeError):
    """Google refused a step of the deletion or could not be reached."""


class AccountDeletionService:
    """Erases an account: payments, alert rules, Firestore data, then the sign-in itself.

    The sign-in goes last: if a step fails, the person can still open the app and try again.
    """

    def __init__(
        self,
        settings: Settings,
        repository: Repository,
        entitlements: EntitlementService,
        billing: BillingService,
        rule_store: FirestoreRuleStore | None = None,
        followed: FollowedAdverts | None = None,
        browsers: AlertBrowsers | None = None,
        *,
        client: httpx.AsyncClient | None = None,
        token_provider: Any = None,
        firestore_api: str = FIRESTORE_API,
        identity_api: str = IDENTITY_API,
    ):
        self._settings = settings
        self._repository = repository
        self._entitlements = entitlements
        self._billing = billing
        self._rule_store = rule_store
        self._followed = followed
        self._browsers = browsers
        self._client = client or httpx.AsyncClient(timeout=20.0)
        self._owns_client = client is None
        self._provider = token_provider or FirebaseTokenProvider(
            scope=SCOPE_CLOUD_PLATFORM,
            credentials_file=settings.firebase_credentials_file,
            credentials_json=settings.firebase_credentials_json_value,
            project_id=settings.firebase_project_id,
        )
        self._firestore_api = firestore_api
        self._identity_api = identity_api

    async def _google(self, method: str, url: str, **kwargs: Any) -> dict[str, Any]:
        try:
            token = await self._provider.get_access_token()
        except Exception as exc:
            raise AccountDeletionError(f"Google authentication failed: {type(exc).__name__}") from exc
        try:
            response = await self._client.request(
                method, url, headers={"Authorization": f"Bearer {token}"}, **kwargs
            )
            payload = response.json()
        except (httpx.HTTPError, ValueError) as exc:
            raise AccountDeletionError(f"Google request failed: {type(exc).__name__}") from exc
        if not (200 <= response.status_code < 300) or not isinstance(payload, dict):
            service = "sign-in" if url.startswith(self._identity_api) else "Firestore"
            raise AccountDeletionError(f"{service} HTTP {response.status_code}")
        return payload

    async def _project_id(self) -> str:
        project_id = clean_text(getattr(self._provider, "project_id", ""))
        if not project_id:
            try:
                await self._provider.get_access_token()
            except Exception as exc:
                raise AccountDeletionError(f"Google authentication failed: {type(exc).__name__}") from exc
            project_id = clean_text(getattr(self._provider, "project_id", ""))
        if not project_id:
            raise AccountDeletionError("Firebase project_id is not configured")
        return project_id

    async def delete(self, uid: str) -> None:
        project_id = await self._project_id()
        accounts = f"{self._identity_api}/projects/{quote(project_id, safe='')}/accounts"
        # Asked first: without the right to manage sign-ins, stop before anything is erased.
        found = await self._google("POST", f"{accounts}:lookup", json={"localId": [uid]})
        async with self._billing.sync_lock:
            cancelled = await self._billing.close_account(uid)
            rules = await self._delete_alert_rules(uid)
            if self._followed is not None:
                await self._followed.forget(uid)
            if self._browsers is not None:
                await self._browsers.forget(uid)
            documents = await self._delete_firestore_data(project_id, uid)
        if found.get("users"):
            await self._google("POST", f"{accounts}:delete", json={"localId": uid})
        self._entitlements.forget(uid)
        logger.info(
            "account_deleted",
            extra={
                "event": "account_deleted",
                "subscriptions": cancelled,
                "alert_rules": rules,
                "documents": documents,
            },
        )

    async def sign_out_everywhere(self, uid: str) -> None:
        """No device can renew its sign-in after this; the pass it already holds lasts an hour at most."""
        project_id = await self._project_id()
        await self._google(
            "POST",
            f"{self._identity_api}/projects/{quote(project_id, safe='')}/accounts:update",
            json={"localId": uid, "validSince": str(int(time.time()))},
        )

    async def _delete_alert_rules(self, uid: str) -> int:
        deleted = 0
        while True:
            rules, _ = self._repository.list_alerts(limit=100, offset=0, user_id=uid)
            if not rules:
                return deleted
            for rule in rules:
                if self._rule_store is not None:
                    await self._rule_store.delete(rule["id"])
                self._repository.delete_alert(rule["id"])
                deleted += 1

    async def _delete_firestore_data(self, project_id: str, uid: str) -> int:
        """Delete ``users/{uid}`` and its collections (one level deep, as in firestore.rules)."""
        database = f"projects/{project_id}/databases/{self._settings.firestore_database_id}/documents"
        root = f"{self._firestore_api}/{quote(database, safe='/()')}"
        user = f"{root}/users/{quote(uid, safe='')}"
        deleted = 0
        listed = await self._google("POST", f"{user}:listCollectionIds", json={"pageSize": PAGE_SIZE})
        for collection in listed.get("collectionIds") or []:
            deleted += await self._delete_collection(root, f"{user}/{quote(collection, safe='')}")
        await self._google(
            "POST",
            f"{root}:commit",
            json={"writes": [{"delete": f"{database}/{path}/{uid}"} for path in ("users", "proReservations")]},
        )
        return deleted

    async def _delete_collection(self, root: str, collection: str) -> int:
        deleted = 0
        while True:
            page = await self._google(
                "GET", collection, params={"pageSize": str(PAGE_SIZE), "mask.fieldPaths": "__name__"}
            )
            names = [document["name"] for document in page.get("documents") or []]
            if not names:
                return deleted
            await self._google("POST", f"{root}:commit", json={"writes": [{"delete": name} for name in names]})
            deleted += len(names)

    async def aclose(self) -> None:
        if self._owns_client:
            await self._client.aclose()
