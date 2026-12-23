import asyncio
import sqlite3
from datetime import datetime, timezone

import httpx
from fastapi.testclient import TestClient

from app.core.firebase_auth import TokenVerificationError
from app.main import create_app
from app.models import AlertRuleCreate, Listing
from app.services.alerts import AlertService, alert_rule_row
from app.services.entitlements import EntitlementService, effective_plan
from app.storage.repository import Repository
from tests.helpers import QueueFetcher, make_settings


class FakeTokenProvider:
    def __init__(self, token: str = "entitlement-token", project_id: str = "demo-project"):
        self.token = token
        self.project_id = project_id
        self.calls = 0

    async def get_access_token(self) -> str:
        self.calls += 1
        return self.token


class FailingTokenProvider:
    project_id = "demo-project"

    async def get_access_token(self) -> str:
        raise RuntimeError("token refresh failed")


class FakeTokenVerifier:
    def __init__(self, tokens: dict[str, str]):
        self.tokens = tokens

    async def verify(self, token: str) -> str:
        if token not in self.tokens:
            raise TokenVerificationError("invalid token")
        return self.tokens[token]


class FakeEntitlements:
    def __init__(self, allowed: bool = False, pro_users: set[str] | None = None):
        self.allowed = allowed
        self.pro_users = pro_users
        self.calls: list[str] = []

    async def can_use_server_alerts(self, user_id: str) -> bool:
        self.calls.append(user_id)
        if not user_id:
            return False
        if self.pro_users is not None:
            return user_id in self.pro_users
        return self.allowed


def test_effective_plan_handles_trial_and_unknown_values():
    now = datetime(2026, 12, 20, 10, 0, tzinfo=timezone.utc).timestamp()
    assert effective_plan(None, now) == "FREE"
    assert effective_plan({}, now) == "FREE"
    assert effective_plan({"plan": {"stringValue": "PRO"}}, now) == "PRO"
    assert effective_plan({"plan": {"stringValue": " business "}}, now) == "BUSINESS"
    assert effective_plan({"plan": {"stringValue": "GOLD"}}, now) == "FREE"

    future = "2026-12-21T10:00:00Z"
    past = "2026-12-19T10:00:00Z"
    free_plan = {"plan": {"stringValue": "FREE"}}
    assert effective_plan({**free_plan, "trialEndsAt": {"timestampValue": future}}, now) == "PRO"
    assert effective_plan({**free_plan, "trialEndsAt": {"timestampValue": past}}, now) == "FREE"
    assert effective_plan({**free_plan, "trialEndsAt": {"timestampValue": "not-a-date"}}, now) == "FREE"
    assert effective_plan({"plan": {"stringValue": "PRO"}, "trialEndsAt": {"timestampValue": past}}, now) == "PRO"


def test_entitlement_service_reads_firestore_caches_and_fails_closed():
    async def scenario():
        requests: list[httpx.Request] = []

        def handler(request: httpx.Request) -> httpx.Response:
            requests.append(request)
            url = str(request.url)
            if "user-pro" in url:
                return httpx.Response(200, json={"fields": {"plan": {"stringValue": "PRO"}}})
            if "user-trial" in url:
                return httpx.Response(
                    200,
                    json={
                        "fields": {
                            "plan": {"stringValue": "FREE"},
                            "trialEndsAt": {"timestampValue": "2030-01-01T00:00:00Z"},
                        }
                    },
                )
            if "user-missing" in url:
                return httpx.Response(404, json={})
            if "user-encoded" in url:
                return httpx.Response(200, json={"fields": {"plan": {"stringValue": "BUSINESS"}}})
            return httpx.Response(500, json={})

        clock = [1_000.0]
        provider = FakeTokenProvider()
        settings = make_settings(
            ":memory:",
            plan_enforcement_enabled=True,
            entitlement_cache_seconds=60,
            firebase_project_id="",
        )
        client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
        service = EntitlementService(settings, client=client, token_provider=provider, clock=lambda: clock[0])

        assert await service.can_use_server_alerts("user-pro") is True
        assert await service.can_use_server_alerts("user-pro") is True
        assert len(requests) == 1
        assert requests[0].url.path.endswith("/users/user-pro/entitlements/current")
        assert requests[0].headers["Authorization"] == "Bearer entitlement-token"
        assert provider.calls == 1

        assert await service.can_use_server_alerts("user-trial") is True
        assert await service.can_use_server_alerts("user-missing") is False
        assert await service.can_use_server_alerts("user-error") is False
        assert await service.can_use_server_alerts("") is False
        # Slashes in a uid are URL-encoded before calling Firestore.
        assert await service.can_use_server_alerts("user-encoded/x") is True
        assert any("/users/user-encoded%2Fx/" in str(req.url) for req in requests)

        clock[0] += 61.0
        assert await service.can_use_server_alerts("user-pro") is True
        assert sum("user-pro" in str(req.url) for req in requests) == 2
        await client.aclose()

        # A token failure is logged and fails closed.
        failing = EntitlementService(settings, token_provider=FailingTokenProvider())
        assert await failing.can_use_server_alerts("user-pro") is False
        await failing.aclose()

        # Enforcement disabled keeps every feature open without any Firestore lookup.
        disabled = EntitlementService(make_settings(":memory:"), token_provider=FailingTokenProvider())
        assert await disabled.can_use_server_alerts("") is True
        await disabled.aclose()

    asyncio.run(scenario())


def test_alert_creation_requires_pro_when_plan_enforcement_is_enabled(tmp_path):
    settings = make_settings(tmp_path / "entitlements-api.db", plan_enforcement_enabled=True)
    fake = FakeEntitlements(pro_users={"pro-user", "other-pro"})
    verifier = FakeTokenVerifier(
        {
            "token-pro": "pro-user",
            "token-free": "free-user",
            "token-other": "other-pro",
        }
    )
    app = create_app(settings, fetcher=QueueFetcher([]), entitlements=fake, token_verifier=verifier)
    headers = {"X-API-Key": "test-secret", "X-Admin-Token": "test-admin"}
    pro_headers = {**headers, "Authorization": "Bearer token-pro"}
    free_headers = {**headers, "Authorization": "Bearer token-free"}
    other_headers = {**headers, "Authorization": "Bearer token-other"}
    base = {"name": "Audi pas cher", "query": "audi"}

    with TestClient(app) as client:
        # Missing or invalid Firebase token is rejected before any plan lookup.
        no_token = client.post("/v1/alerts", json=base, headers=headers)
        assert no_token.status_code == 401
        assert no_token.json()["detail"].startswith("firebase_token_required")
        bad_token = client.post("/v1/alerts", json=base, headers={**headers, "Authorization": "Bearer nope"})
        assert bad_token.status_code == 401
        assert bad_token.json()["detail"] == "invalid_firebase_token"
        assert fake.calls == []

        # A Free account cannot spoof a Pro userId: the verified token uid is used instead.
        spoof = client.post("/v1/alerts", json={**base, "user_id": "pro-user"}, headers=free_headers)
        assert spoof.status_code == 403
        assert "user_id_mismatch" in spoof.json()["detail"]
        spoof_pro = client.post("/v1/alerts", json={**base, "user_id": "other-pro"}, headers=pro_headers)
        assert spoof_pro.status_code == 403
        assert "user_id_mismatch" in spoof_pro.json()["detail"]

        # A Free account without userId is refused by the plan check (uid from token).
        free_attempt = client.post("/v1/alerts", json=base, headers=free_headers)
        assert free_attempt.status_code == 403
        assert "plan_upgrade_required" in free_attempt.json()["detail"]
        assert "free-user" in fake.calls

        # A Pro account creates a rule without sending userId; the token uid becomes the owner.
        created = client.post("/v1/alerts", json=base, headers=pro_headers)
        assert created.status_code == 201
        alert_id = created.json()["id"]
        assert "user_id" not in created.json()
        assert client.app.state.runtime.repository.get_alert(alert_id)["user_id"] == "pro-user"
        matching = client.post("/v1/alerts", json={**base, "user_id": "pro-user"}, headers=pro_headers)
        assert matching.status_code == 201
        invalid_uid = client.post("/v1/alerts", json={**base, "user_id": "bad uid!"}, headers=pro_headers)
        assert invalid_uid.status_code == 422

        # PATCH needs a token, the owner identity, and forbids reassignment.
        assert client.patch(f"/v1/alerts/{alert_id}", json={"name": "x"}, headers=headers).status_code == 401
        other_patch = client.patch(f"/v1/alerts/{alert_id}", json={"name": "Audi 2"}, headers=other_headers)
        assert other_patch.status_code == 403
        assert "not_alert_owner" in other_patch.json()["detail"]
        reassign = client.patch(f"/v1/alerts/{alert_id}", json={"user_id": "other-pro"}, headers=pro_headers)
        assert reassign.status_code == 403
        assert "owner_change_forbidden" in reassign.json()["detail"]
        patched = client.patch(f"/v1/alerts/{alert_id}", json={"name": "Audi 2"}, headers=pro_headers)
        assert patched.status_code == 200
        assert patched.json()["name"] == "Audi 2"

        # A downgraded owner can no longer edit the rule.
        fake.pro_users = set()
        blocked_patch = client.patch(f"/v1/alerts/{alert_id}", json={"name": "Audi 3"}, headers=pro_headers)
        assert blocked_patch.status_code == 403
        assert "plan_upgrade_required" in blocked_patch.json()["detail"]
        fake.pro_users = {"pro-user", "other-pro"}

        # A legacy unowned rule can neither be claimed nor edited through the API under enforcement.
        legacy_row = alert_rule_row(AlertRuleCreate(name="Legacy rule").model_dump())
        legacy_id = client.app.state.runtime.repository.create_alert(legacy_row)
        claimed = client.patch(f"/v1/alerts/{legacy_id}", json={"name": "Legacy 2"}, headers=pro_headers)
        assert claimed.status_code == 403
        assert "not_alert_owner" in claimed.json()["detail"]
        legacy_stored = client.app.state.runtime.repository.get_alert(legacy_id)
        assert legacy_stored["user_id"] == ""
        assert legacy_stored["name"] == "Legacy rule"
        assert client.get(f"/v1/alerts/{legacy_id}", headers=pro_headers).status_code == 403

        # DELETE also needs the owner's Firebase token: another account or no token cannot delete.
        assert client.delete(f"/v1/alerts/{alert_id}", headers=other_headers).status_code == 403
        assert client.delete(f"/v1/alerts/{alert_id}", headers=headers).status_code == 401
        assert client.delete(f"/v1/alerts/{alert_id}", headers=pro_headers).status_code == 204
        assert client.app.state.runtime.repository.get_alert(alert_id) is None


def test_legacy_mode_forbids_alert_owner_reassignment(tmp_path):
    settings = make_settings(tmp_path / "entitlements-legacy.db")
    app = create_app(settings, fetcher=QueueFetcher([]))
    headers = {"X-API-Key": "test-secret", "X-Admin-Token": "test-admin"}
    with TestClient(app) as client:
        created = client.post(
            "/v1/alerts",
            json={"name": "Audi", "query": "audi", "user_id": "owner-a"},
            headers=headers,
        )
        assert created.status_code == 201
        alert_id = created.json()["id"]
        reassign = client.patch(
            f"/v1/alerts/{alert_id}", json={"user_id": "owner-b"}, headers=headers
        )
        assert reassign.status_code == 403
        assert "owner_change_forbidden" in reassign.json()["detail"]
        rename = client.patch(f"/v1/alerts/{alert_id}", json={"name": "Audi 2"}, headers=headers)
        assert rename.status_code == 200
        same_owner = client.patch(
            f"/v1/alerts/{alert_id}", json={"user_id": "owner-a"}, headers=headers
        )
        assert same_owner.status_code == 200


def test_alert_dispatch_rechecks_plan_and_skips_downgraded_rules():
    async def scenario():
        repo = Repository(":memory:")
        row = alert_rule_row(
            AlertRuleCreate(name="Audi BE", user_id="user-1", webhook_url="https://hooks.example/alert").model_dump()
        )
        alert_id = repo.create_alert(row)
        listing = Listing(
            source="2dehands",
            source_listing_id="a1",
            country="BE",
            url="https://example.test/a1",
            title="Audi A3 2020",
            brand="Audi",
            model="A3",
            price=15000,
        )

        class Notifier:
            def __init__(self):
                self.webhooks: list[tuple[str, dict]] = []

            async def send_webhook(self, url: str, payload: dict) -> None:
                self.webhooks.append((url, payload))

        settings = make_settings(":memory:", plan_enforcement_enabled=True)
        notifier = Notifier()
        allowed = AlertService(repo, settings, notifier=notifier, entitlements=FakeEntitlements(allowed=True))
        events = await allowed.on_listing_created(listing)
        assert len(events) == 1 and events[0]["status"] == "sent"
        assert len(notifier.webhooks) == 1

        blocked = AlertService(repo, settings, notifier=notifier, entitlements=FakeEntitlements(allowed=False))
        assert await blocked.on_listing_created(listing) == []
        assert len(notifier.webhooks) == 1
        assert repo.get_alert(alert_id)["user_id"] == "user-1"
        repo.close()

    asyncio.run(scenario())


def test_legacy_alert_rules_table_gets_user_id_column(tmp_path):
    db_path = tmp_path / "legacy-alerts.db"
    conn = sqlite3.connect(db_path)
    conn.execute(
        """
        CREATE TABLE alert_rules (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            name TEXT NOT NULL,
            query TEXT NOT NULL DEFAULT '',
            sources TEXT NOT NULL DEFAULT '[]',
            countries TEXT NOT NULL DEFAULT '[]',
            brand TEXT NOT NULL DEFAULT '',
            model TEXT NOT NULL DEFAULT '',
            fuel TEXT NOT NULL DEFAULT '',
            gearbox TEXT NOT NULL DEFAULT '',
            body_type TEXT NOT NULL DEFAULT '',
            min_price REAL,
            max_price REAL,
            min_year INTEGER,
            max_year INTEGER,
            min_mileage_km INTEGER,
            max_mileage_km INTEGER,
            webhook_url TEXT NOT NULL DEFAULT '',
            fcm_token TEXT NOT NULL DEFAULT '',
            enabled INTEGER NOT NULL DEFAULT 1,
            created_at TEXT NOT NULL,
            updated_at TEXT NOT NULL,
            last_triggered_at TEXT
        )
        """
    )
    conn.commit()
    conn.close()

    repo = Repository(str(db_path))
    row = alert_rule_row(AlertRuleCreate(name="Ancienne règle").model_dump())
    legacy_id = repo.create_alert(row)
    assert repo.get_alert(legacy_id)["user_id"] == ""

    owned_id = repo.create_alert(alert_rule_row(AlertRuleCreate(name="Nouvelle règle", user_id="u-42").model_dump()))
    assert repo.get_alert(owned_id)["user_id"] == "u-42"
    repo.close()
