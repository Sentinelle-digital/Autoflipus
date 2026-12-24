from __future__ import annotations

import logging
import time
from datetime import datetime, timezone
from typing import Any
from urllib.parse import quote

import httpx

from ..config import Settings
from ..core.firebase import SCOPE_FIRESTORE, FirebaseTokenProvider
from ..core.normalize import clean_text

logger = logging.getLogger(__name__)

ENTITLEMENT_ENDPOINT = (
    "https://firestore.googleapis.com/v1/projects/{project_id}/databases/{database_id}/documents/"
    "users/{user_id}/entitlements/current"
)

PRO_PLANS = {"PRO", "BUSINESS"}


class EntitlementStoreError(RuntimeError):
    """The user's plan could not be read from or written to Firestore."""


def string_field(fields: dict[str, Any], name: str) -> str:
    """Text of a Firestore REST ``stringValue`` field, empty when absent."""
    field = fields.get(name)
    return clean_text(field.get("stringValue", "")) if isinstance(field, dict) else ""


def effective_plan(fields: dict[str, Any] | None, now: float | None = None) -> str:
    """Plan actif déduit des champs Firestore ``users/{uid}/entitlements/current``.

    Un essai gratuit actif (``trialEndsAt`` dans le futur) accorde le plan Pro.
    Toute valeur absente ou inconnue retombe sur Gratuit.
    """
    if not isinstance(fields, dict) or not fields:
        return "FREE"
    plan = string_field(fields, "plan").upper()
    if plan not in PRO_PLANS:
        plan = "FREE"
    trial_field = fields.get("trialEndsAt")
    raw_trial = clean_text(trial_field.get("timestampValue", "")) if isinstance(trial_field, dict) else ""
    if plan == "FREE" and raw_trial:
        try:
            trial_end = datetime.fromisoformat(raw_trial.replace("Z", "+00:00"))
            if trial_end.tzinfo is None:
                trial_end = trial_end.replace(tzinfo=timezone.utc)
            if trial_end.timestamp() > (time.time() if now is None else now):
                return "PRO"
        except ValueError:
            pass
    return plan


class EntitlementService:
    """Plan d'un utilisateur : lu pour les paywalls côté serveur, écrit par la facturation.

    Quand ``plan_enforcement_enabled`` est faux, toutes les fonctions sont ouvertes
    (comportement historique). Quand il est vrai, une erreur de lecture ou un document
    absent verrouille les fonctions Pro (fail closed) et le résultat est mis en cache
    ``entitlement_cache_seconds`` secondes pour éviter un appel Firestore par règle.
    """

    def __init__(
        self,
        settings: Settings,
        *,
        client: httpx.AsyncClient | None = None,
        token_provider: Any = None,
        endpoint: str = ENTITLEMENT_ENDPOINT,
        clock=time.time,
    ):
        self._settings = settings
        self._client = client or httpx.AsyncClient(
            timeout=settings.alert_webhook_timeout_seconds,
            follow_redirects=True,
        )
        self._owns_client = client is None
        self._token_provider = token_provider
        self._endpoint = endpoint
        self._clock = clock
        self._cache: dict[str, tuple[float, str]] = {}

    @property
    def enforcement_enabled(self) -> bool:
        return bool(self._settings.plan_enforcement_enabled)

    def _provider(self) -> Any:
        if self._token_provider is None:
            self._token_provider = FirebaseTokenProvider(
                scope=SCOPE_FIRESTORE,
                credentials_file=self._settings.firebase_credentials_file,
                credentials_json=self._settings.firebase_credentials_json_value,
                project_id=self._settings.firebase_project_id,
            )
        return self._token_provider

    async def plan_for(self, user_id: str) -> str:
        uid = clean_text(user_id)
        if not uid:
            return "FREE"
        now = self._clock()
        cached = self._cache.get(uid)
        if cached is not None and cached[0] > now:
            return cached[1]
        ttl = max(0, int(self._settings.entitlement_cache_seconds))
        try:
            plan = await self._fetch_plan(uid)
        except Exception as exc:
            logger.warning(
                "entitlement_lookup_failed",
                extra={"event": "entitlement_lookup_failed", "error_type": type(exc).__name__},
            )
            # Fail closed, with a short negative cache so one outage does not trigger
            # a Firestore lookup for every alert rule on every listing.
            if ttl > 0:
                self._cache[uid] = (now + min(ttl, 30), "FREE")
            return "FREE"
        if ttl > 0:
            self._cache[uid] = (now + ttl, plan)
        return plan

    async def _fetch_plan(self, user_id: str) -> str:
        return effective_plan(await self.read_fields(user_id), self._clock())

    async def _send(self, method: str, user_id: str, suffix: str = "", **kwargs: Any) -> httpx.Response:
        """Call Firestore on the user's plan document, or on ``documents<suffix>`` when given."""
        provider = self._provider()
        try:
            access_token = await provider.get_access_token()
        except Exception as exc:
            raise EntitlementStoreError(f"Firestore authentication failed: {type(exc).__name__}") from exc
        url = self._document_url(user_id)
        if suffix:
            url = url.partition("/documents/")[0] + "/documents" + suffix
        try:
            return await self._client.request(
                method,
                url,
                headers={"Authorization": f"Bearer {access_token}", "Accept": "application/json"},
                **kwargs,
            )
        except httpx.HTTPError as exc:
            raise EntitlementStoreError(f"Firestore network error: {type(exc).__name__}") from exc

    def _document_url(self, user_id: str) -> str:
        project_id = clean_text(getattr(self._provider(), "project_id", "")) or self._settings.firebase_project_id
        if not project_id:
            raise EntitlementStoreError("Firebase project_id is not configured")
        return self._endpoint.format(
            project_id=project_id,
            database_id=quote(self._settings.firestore_database_id, safe="()"),
            user_id=quote(user_id, safe=""),
        )

    async def _read_document(self, user_id: str) -> dict[str, Any]:
        response = await self._send("GET", user_id)
        if response.status_code == 404:
            return {}
        if not (200 <= response.status_code < 300):
            raise EntitlementStoreError(f"Firestore HTTP {response.status_code}")
        payload = response.json()
        return payload if isinstance(payload, dict) else {}

    async def read_fields(self, user_id: str) -> dict[str, Any]:
        """Raw Firestore fields of the plan document, empty when the user has none."""
        fields = (await self._read_document(user_id)).get("fields")
        return fields if isinstance(fields, dict) else {}

    async def write_fields(self, user_id: str, fields: dict[str, Any]) -> None:
        """Write only these fields (the others stay as they are) and forget the cached plan."""
        response = await self._send(
            "PATCH", user_id, params={"updateMask.fieldPaths": list(fields)}, json={"fields": fields}
        )
        if not (200 <= response.status_code < 300):
            raise EntitlementStoreError(f"Firestore HTTP {response.status_code}")
        self._cache.pop(user_id, None)

    def forget(self, user_id: str) -> None:
        """Drop the cached plan of an account that was just deleted."""
        self._cache.pop(user_id, None)

    async def _commit(self, user_id: str, writes: list[dict[str, Any]]) -> str:
        """Apply all the writes or none. Empty string on success, else Firestore's error status."""
        response = await self._send("POST", user_id, ":commit", json={"writes": writes})
        if 200 <= response.status_code < 300:
            return ""
        try:
            status = str(response.json()["error"]["status"])
        except (KeyError, TypeError, ValueError):
            status = ""
        if status not in {"ALREADY_EXISTS", "FAILED_PRECONDITION", "ABORTED"}:
            raise EntitlementStoreError(f"Firestore HTTP {response.status_code} {status}".strip())
        return status

    async def add_credits(self, user_id: str, credits: int, purchase_id: str) -> bool:
        """Add bought AI credits once per purchase. False when this purchase was already counted."""
        document = self._document_url(user_id).partition("/v1/")[2]
        receipt = document.removesuffix("entitlements/current") + f"creditPurchases/{purchase_id}"
        status = await self._commit(
            user_id,
            [
                {
                    # The receipt can only be created once: a repeated webhook stops here.
                    "update": {"name": receipt, "fields": {"credits": {"integerValue": str(credits)}}},
                    "updateTransforms": [{"fieldPath": "createdAt", "setToServerValue": "REQUEST_TIME"}],
                    "currentDocument": {"exists": False},
                },
                {
                    "update": {"name": document, "fields": {}},
                    "updateMask": {"fieldPaths": []},
                    "updateTransforms": [
                        {"fieldPath": "aiCredits", "increment": {"integerValue": str(credits)}},
                        {"fieldPath": "updatedAt", "setToServerValue": "REQUEST_TIME"},
                    ],
                },
            ],
        )
        if status == "ALREADY_EXISTS":
            return False
        if status:
            raise EntitlementStoreError(f"Firestore {status}")
        return True

    async def consume_credit(self, user_id: str) -> int | None:
        """Take one AI credit and return what is left, or None when there was none."""
        for _ in range(5):
            document = await self._read_document(user_id)
            field = (document.get("fields") or {}).get("aiCredits")
            credits = int(field.get("integerValue", 0)) if isinstance(field, dict) else 0
            if credits <= 0:
                return None
            status = await self._commit(
                user_id,
                [
                    {
                        "update": {
                            "name": document["name"],
                            "fields": {"aiCredits": {"integerValue": str(credits - 1)}},
                        },
                        "updateMask": {"fieldPaths": ["aiCredits"]},
                        # Refused if a purchase or another analysis changed the balance meanwhile.
                        "currentDocument": {"updateTime": document["updateTime"]},
                    }
                ],
            )
            if not status:
                return credits - 1
        raise EntitlementStoreError("credit balance keeps changing")

    async def can_use_server_alerts(self, user_id: str) -> bool:
        if not self.enforcement_enabled:
            return True
        if not clean_text(user_id):
            return False
        return await self.plan_for(user_id) in PRO_PLANS

    async def aclose(self) -> None:
        if self._owns_client:
            await self._client.aclose()
