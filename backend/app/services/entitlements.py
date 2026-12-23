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


def effective_plan(fields: dict[str, Any] | None, now: float | None = None) -> str:
    """Plan actif déduit des champs Firestore ``users/{uid}/entitlements/current``.

    Un essai gratuit actif (``trialEndsAt`` dans le futur) accorde le plan Pro.
    Toute valeur absente ou inconnue retombe sur Gratuit.
    """
    if not isinstance(fields, dict) or not fields:
        return "FREE"
    plan_field = fields.get("plan")
    plan = clean_text(plan_field.get("stringValue", "")) if isinstance(plan_field, dict) else ""
    plan = plan.upper()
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
    """Lecture seule du plan d'un utilisateur pour les paywalls côté serveur.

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
        provider = self._provider()
        try:
            access_token = await provider.get_access_token()
        except Exception as exc:
            raise RuntimeError(f"Firestore authentication failed: {type(exc).__name__}") from exc
        project_id = clean_text(getattr(provider, "project_id", "")) or self._settings.firebase_project_id
        if not project_id:
            raise RuntimeError("Firebase project_id is not configured")
        url = self._endpoint.format(
            project_id=project_id,
            database_id=quote(self._settings.firestore_database_id, safe="()"),
            user_id=quote(user_id, safe=""),
        )
        response = await self._client.get(
            url,
            headers={"Authorization": f"Bearer {access_token}", "Accept": "application/json"},
        )
        if response.status_code == 404:
            return "FREE"
        if not (200 <= response.status_code < 300):
            raise RuntimeError(f"Firestore HTTP {response.status_code}")
        payload = response.json()
        fields = payload.get("fields") if isinstance(payload, dict) else None
        return effective_plan(fields or {}, self._clock())

    async def can_use_server_alerts(self, user_id: str) -> bool:
        if not self.enforcement_enabled:
            return True
        if not clean_text(user_id):
            return False
        return await self.plan_for(user_id) in PRO_PLANS

    async def aclose(self) -> None:
        if self._owns_client:
            await self._client.aclose()
