from __future__ import annotations

import hashlib
import logging
import math
import time
from dataclasses import dataclass
from datetime import datetime, timedelta, timezone
from typing import Any
from urllib.parse import quote

import httpx

from ..config import Settings
from ..core.firebase import SCOPE_CLOUD_PLATFORM, FirebaseTokenProvider
from ..core.normalize import clean_text
from .billing import BillingService
from .entitlements import PRO_PLANS, EntitlementService, string_field, trial_end

logger = logging.getLogger(__name__)

IDENTITY_API = "https://identitytoolkit.googleapis.com/v1"


class TrialError(RuntimeError):
    """Google refused a step of the trial or could not be reached."""


class TrialRefused(RuntimeError):
    """This account cannot have the trial for now. The message is the API error code."""


@dataclass(frozen=True)
class Trial:
    ends_at: datetime
    # True while Pro is not for sale: the trial goes on after ends_at.
    open_ended: bool


def trial_key(email: str) -> str:
    """Fingerprint of a mailbox: the variants of one Gmail address (dots, +tag) give the same one."""
    local, _, domain = email.strip().lower().rpartition("@")
    local = local.partition("+")[0]
    if domain in {"gmail.com", "googlemail.com"}:
        local, domain = local.replace(".", ""), "gmail.com"
    return hashlib.sha256(f"{local}@{domain}".encode()).hexdigest()


class TrialService:
    """Gives the free Pro days, once per mailbox.

    The fingerprint of the address outlives the account: whoever deletes an account and comes back
    finds the same end date again, not a new trial.
    """

    def __init__(
        self,
        settings: Settings,
        entitlements: EntitlementService,
        billing: BillingService,
        *,
        client: httpx.AsyncClient | None = None,
        token_provider: Any = None,
        identity_api: str = IDENTITY_API,
        clock=time.time,
    ):
        self._settings = settings
        self._entitlements = entitlements
        self._billing = billing
        self._client = client or httpx.AsyncClient(timeout=10.0)
        self._owns_client = client is None
        self._provider = token_provider or FirebaseTokenProvider(
            scope=SCOPE_CLOUD_PLATFORM,
            credentials_file=settings.firebase_credentials_file,
            credentials_json=settings.firebase_credentials_json_value,
            project_id=settings.firebase_project_id,
        )
        self._identity_api = identity_api
        self._clock = clock

    async def start(self, uid: str) -> Trial | None:
        """The trial of this account, started now if it never had one. None on a paid plan."""
        # Same lock as payments and deletion: neither may change the account meanwhile.
        async with self._billing.sync_lock:
            fields = await self._entitlements.read_fields(uid)
            if string_field(fields, "plan").upper() in PRO_PLANS:
                return None
            already = trial_end(fields)
            if already is not None:
                return self._trial(already)
            # Once Pro is on sale, new accounts get their free days with the subscription.
            if self._settings.trial_days <= 0 or self._billing.live:
                raise TrialRefused("trial_closed")
            email = await self.verified_email(uid)
            wanted = datetime.fromtimestamp(int(self._clock()), timezone.utc) + timedelta(
                days=self._settings.trial_days
            )
            ends_at = await self._entitlements.grant_trial(uid, trial_key(email), wanted)
        logger.info("trial_given", extra={"event": "trial_given", "is_new": ends_at == wanted})
        return self._trial(ends_at)

    async def before_first_payment(self, uid: str) -> tuple[datetime | None, str]:
        """Free days left before a new subscriber pays: their end, and the mailbox key for new ones."""
        now = datetime.fromtimestamp(int(self._clock()), timezone.utc)
        fields = await self._entitlements.read_fields(uid)
        if string_field(fields, "plan").upper() in PRO_PLANS:
            return None, ""
        own_end = trial_end(fields)
        if own_end is not None:
            # While no trial stops, the promised 14 days are what a tester's subscription follows.
            shown = self._trial(own_end)
            return (shown.ends_at if shown.ends_at > now else None), ""
        if self._settings.trial_days <= 0:
            return None, ""
        key = trial_key(await self.verified_email(uid))
        if await self._entitlements.read_document(f"trialGrants/{key}"):
            return None, ""
        return now + timedelta(days=self._settings.trial_days), key

    def _trial(self, own_end: datetime) -> Trial:
        until = self._entitlements.trials_run_until
        if math.isinf(until):
            return Trial(own_end, open_ended=True)
        return Trial(max(own_end, datetime.fromtimestamp(until, timezone.utc)), open_ended=False)

    async def verified_email(self, uid: str) -> str:
        try:
            token = await self._provider.get_access_token()
            project_id = clean_text(getattr(self._provider, "project_id", ""))
            response = await self._client.post(
                f"{self._identity_api}/projects/{quote(project_id, safe='')}/accounts:lookup",
                headers={"Authorization": f"Bearer {token}"},
                json={"localId": [uid]},
            )
            payload = response.json()
        except Exception as exc:
            raise TrialError(f"sign-in lookup failed: {type(exc).__name__}") from exc
        if not (200 <= response.status_code < 300) or not isinstance(payload, dict):
            raise TrialError(f"sign-in HTTP {response.status_code}")
        users = payload.get("users") or []
        if not users:
            # Deleted a moment ago: its sign-in token still works for up to an hour.
            raise TrialRefused("account_not_found")
        email = clean_text(users[0].get("email"))
        if not email or users[0].get("emailVerified") is not True:
            raise TrialRefused("email_not_verified")
        return email

    async def aclose(self) -> None:
        if self._owns_client:
            await self._client.aclose()
