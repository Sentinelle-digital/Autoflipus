from __future__ import annotations

import asyncio
import logging
import math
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

# Written by the server only: firestore.rules refuses what it does not name.
AI_SPENDING_COLLECTION = "server_ai_spending"

PRO_PLANS = {"PRO", "BUSINESS"}


class EntitlementStoreError(RuntimeError):
    """The user's plan could not be read from or written to Firestore."""


def string_field(fields: dict[str, Any], name: str) -> str:
    """Text of a Firestore REST ``stringValue`` field, empty when absent."""
    field = fields.get(name)
    return clean_text(field.get("stringValue", "")) if isinstance(field, dict) else ""


def trial_end(fields: dict[str, Any] | None) -> datetime | None:
    """End of the free trial, None when the account never had one (or the value is unreadable)."""
    field = (fields or {}).get("trialEndsAt")
    raw = clean_text(field.get("timestampValue", "")) if isinstance(field, dict) else ""
    try:
        ends_at = datetime.fromisoformat(raw.replace("Z", "+00:00"))
    except ValueError:
        return None
    return ends_at if ends_at.tzinfo is not None else ends_at.replace(tzinfo=timezone.utc)


def effective_plan(
    fields: dict[str, Any] | None, now: float | None = None, trials_run_until: float = 0.0
) -> str:
    """Plan actif déduit des champs Firestore ``users/{uid}/entitlements/current``.

    Un essai gratuit actif (``trialEndsAt`` ou ``trials_run_until`` dans le futur) accorde le plan Pro.
    Toute valeur absente ou inconnue retombe sur Gratuit.
    """
    if not isinstance(fields, dict) or not fields:
        return "FREE"
    plan = string_field(fields, "plan").upper()
    if plan not in PRO_PLANS:
        plan = "FREE"
    ends_at = trial_end(fields)
    if plan == "FREE" and ends_at is not None:
        if max(ends_at.timestamp(), trials_run_until) > (time.time() if now is None else now):
            return "PRO"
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

    @property
    def trials_run_until(self) -> float:
        """Moment before which no trial stops: infinity while Pro is not for sale."""
        day = self._settings.trials_run_until
        return math.inf if day is None else datetime.combine(day, datetime.min.time(), timezone.utc).timestamp()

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
            fields = await self.read_fields(uid)
            plan = effective_plan(fields, now, self.trials_run_until)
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
            expires = now + ttl
            ends_at = trial_end(fields)
            if ends_at is not None and plan != "FREE":
                last_moment = max(ends_at.timestamp(), self.trials_run_until)
                expires = min(expires, last_moment) if last_moment > now else expires
            self._cache[uid] = (expires, plan)
        return plan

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

    async def _read_document(self, user_id: str, suffix: str = "") -> dict[str, Any]:
        response = await self._send("GET", user_id, suffix)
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
        if status not in {"ALREADY_EXISTS", "FAILED_PRECONDITION", "ABORTED", "NOT_FOUND"}:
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

    async def grant_trial(self, user_id: str, receipt_id: str, ends_at: datetime) -> datetime:
        """Start a trial once per ``receipt_id``. A receipt used before gives its own end date back."""
        document = self._document_url(user_id).partition("/v1/")[2]
        # Outside users/{uid}: it stays when the account is deleted, and only the server can read it.
        receipt = f"/trialGrants/{receipt_id}"
        fields = {"trialEndsAt": {"timestampValue": ends_at.isoformat().replace("+00:00", "Z")}}
        status = await self._commit(
            user_id,
            [
                {
                    "update": {"name": document.partition("/documents/")[0] + "/documents" + receipt, "fields": fields},
                    "currentDocument": {"exists": False},
                },
                {
                    "update": {"name": document, "fields": fields},
                    "updateMask": {"fieldPaths": ["trialEndsAt"]},
                    "updateTransforms": [{"fieldPath": "updatedAt", "setToServerValue": "REQUEST_TIME"}],
                },
            ],
        )
        if not status:
            self._cache.pop(user_id, None)
            return ends_at
        if status != "ALREADY_EXISTS":
            raise EntitlementStoreError(f"Firestore {status}")
        response = await self._send("GET", user_id, receipt)
        used = response.json().get("fields") if response.status_code == 200 else None
        first_end = trial_end(used)
        if first_end is None:
            raise EntitlementStoreError(f"unreadable trial receipt, HTTP {response.status_code}")
        await self.write_fields(user_id, {"trialEndsAt": used["trialEndsAt"]})
        return first_end

    async def read_document(self, path: str) -> dict[str, Any]:
        """Fields of a server-only document, empty when it does not exist."""
        response = await self._send("GET", "-", f"/{path}")
        if response.status_code == 404:
            return {}
        if response.status_code != 200:
            raise EntitlementStoreError(f"Firestore HTTP {response.status_code}")
        return response.json().get("fields") or {}

    async def create_document(self, path: str, fields: dict[str, Any]) -> bool:
        """Create a server-only document. False when it already exists: nothing is changed then."""
        status = await self._commit(
            "-", [{"update": {"name": self._document_name(path), "fields": fields}, "currentDocument": {"exists": False}}]
        )
        if status and status != "ALREADY_EXISTS":
            raise EntitlementStoreError(f"Firestore {status}")
        return not status

    async def write_document(self, path: str, fields: dict[str, Any]) -> None:
        """Write only these fields of a server-only document that exists."""
        params = {"updateMask.fieldPaths": list(fields), "currentDocument.exists": "true"}
        response = await self._send("PATCH", "-", f"/{path}", params=params, json={"fields": fields})
        if response.status_code not in (200, 404):  # 404: its account was deleted meanwhile.
            raise EntitlementStoreError(f"Firestore HTTP {response.status_code}")

    async def put_document(self, path: str, fields: dict[str, Any]) -> None:
        """Write a whole server-only document, new or not."""
        await self._write_one({"update": {"name": self._document_name(path), "fields": fields}})

    async def delete_document(self, path: str) -> None:
        """Delete a server-only document, if there is one."""
        await self._write_one({"delete": self._document_name(path)})

    def _document_name(self, path: str) -> str:
        return self._document_url("-").partition("/v1/")[2].partition("/documents/")[0] + "/documents/" + path

    async def _write_one(self, write: dict[str, Any]) -> None:
        # The project is only known once signed in.
        await self._provider().get_access_token()
        status = await self._commit("-", [write])
        if status:
            raise EntitlementStoreError(f"Firestore {status}")

    async def list_documents(self, collection: str) -> list[tuple[str, dict[str, Any]]]:
        """Every document of a server-only collection: its id and its fields."""
        found: list[tuple[str, dict[str, Any]]] = []
        page_token = ""
        while True:
            params = {"pageSize": "300", **({"pageToken": page_token} if page_token else {})}
            response = await self._send("GET", "-", f"/{collection}", params=params)
            if response.status_code != 200:
                raise EntitlementStoreError(f"Firestore HTTP {response.status_code}")
            payload = response.json()
            for document in payload.get("documents") or []:
                found.append((document["name"].rpartition("/")[2], document.get("fields") or {}))
            page_token = payload.get("nextPageToken") or ""
            if not page_token:
                return found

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

    async def refund_credit(self, user_id: str, refund_id: str) -> None:
        """Give one credit back. The receipt makes it safe to try again after a lost answer."""
        document = self._document_url(user_id).partition("/v1/")[2]
        receipt = document.removesuffix("entitlements/current") + f"creditRefunds/{refund_id}"
        writes = [
            {
                "update": {"name": receipt, "fields": {}},
                "updateTransforms": [{"fieldPath": "createdAt", "setToServerValue": "REQUEST_TIME"}],
                "currentDocument": {"exists": False},
            },
            {
                "update": {"name": document, "fields": {}},
                "updateMask": {"fieldPaths": []},
                "updateTransforms": [{"fieldPath": "aiCredits", "increment": {"integerValue": "1"}}],
                # Nothing to give back to an account deleted meanwhile.
                "currentDocument": {"exists": True},
            },
        ]
        for remaining in (2, 1, 0):
            try:
                await self._commit(user_id, writes)
                return
            except EntitlementStoreError:
                if not remaining:
                    raise
                await asyncio.sleep(0.5)

    async def count_ai_use(self, user_id: str, day: str, limit: int, *, negotiation: bool) -> bool:
        """Count one analysis on ``users/{uid}/usage/{day}``. False when the limit is reached.

        The app shows this document and older versions write it, but the rules only let it go up.
        """
        path = f"/users/{quote(user_id, safe='')}/usage/{day}"
        for _ in range(5):
            document = await self._read_document(user_id, path)
            fields = document.get("fields") or {}
            used = {
                name: int((fields.get(name) or {}).get("integerValue", 0))
                for name in ("aiAnalyses", "negotiationDrafts")
            }
            if used["aiAnalyses"] >= limit:
                return False
            used["aiAnalyses"] += 1
            used["negotiationDrafts"] += int(negotiation)
            values = {name: {"integerValue": str(value)} for name, value in used.items()}
            stamps = ["updatedAt"]
            if not document:
                stamps.append("createdAt")
                values |= {
                    "userId": {"stringValue": user_id},
                    "dayKey": {"stringValue": day},
                    "alertChecks": {"integerValue": "0"},
                }
            status = await self._commit(
                user_id,
                [
                    {
                        "update": {"name": self._name(user_id, path), "fields": values},
                        "updateMask": {"fieldPaths": list(values)},
                        "updateTransforms": [
                            {"fieldPath": stamp, "setToServerValue": "REQUEST_TIME"} for stamp in stamps
                        ],
                        # Refused if another analysis was counted meanwhile.
                        "currentDocument": (
                            {"updateTime": document["updateTime"]} if document else {"exists": False}
                        ),
                    }
                ],
            )
            if not status:
                return True
        raise EntitlementStoreError("usage keeps changing")

    async def uncount_ai_use(self, user_id: str, day: str, *, negotiation: bool) -> None:
        names = ["aiAnalyses", *(["negotiationDrafts"] if negotiation else [])]
        await self._increment(user_id, f"/users/{quote(user_id, safe='')}/usage/{day}", names, -1, must_exist=True)

    async def read_free_ai_spending(self, day: str) -> int:
        """Millionths of a dollar spent that day on analyses that nobody paid for."""
        fields = (await self._read_document("", f"/{AI_SPENDING_COLLECTION}/{day}")).get("fields") or {}
        return int((fields.get("freeMicros") or {}).get("integerValue", 0))

    async def add_free_ai_spending(self, day: str, micros: int) -> None:
        await self._increment("", f"/{AI_SPENDING_COLLECTION}/{day}", ["freeMicros"], micros)

    def _name(self, user_id: str, path: str) -> str:
        return self._document_url(user_id).partition("/v1/")[2].partition("/documents/")[0] + "/documents" + path

    async def _increment(
        self, user_id: str, path: str, names: list[str], amount: int, *, must_exist: bool = False
    ) -> None:
        write: dict[str, Any] = {
            "update": {"name": self._name(user_id, path), "fields": {}},
            "updateMask": {"fieldPaths": []},
            "updateTransforms": [
                {"fieldPath": name, "increment": {"integerValue": str(amount)}} for name in names
            ],
        }
        if must_exist:
            write["currentDocument"] = {"exists": True}
        status = await self._commit(user_id, [write])
        if status and not must_exist:
            raise EntitlementStoreError(f"Firestore {status}")

    async def can_use_server_alerts(self, user_id: str) -> bool:
        if not self.enforcement_enabled:
            return True
        if not clean_text(user_id):
            return False
        return await self.plan_for(user_id) in PRO_PLANS

    async def is_trial(self, user_id: str) -> bool:
        """True when the account is Pro only thanks to the free days."""
        fields = await self.read_fields(user_id)
        return string_field(fields, "plan").upper() not in PRO_PLANS

    async def aclose(self) -> None:
        if self._owns_client:
            await self._client.aclose()
