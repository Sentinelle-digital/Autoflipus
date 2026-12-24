import asyncio
import json
from datetime import datetime, timezone

import httpx
import pytest
from fastapi.testclient import TestClient

from app.main import create_app
from app.services.alerts import alert_rule_row
from app.services.entitlements import EntitlementService
from app.services.trial import TrialService, trial_key
from app.storage.repository import Repository
from tests.helpers import QueueFetcher
from tests.test_billing import HEADERS, LIVE, NOW, UID, FakeProvider, FakeVerifier, Shop, checkout

DAY = 86_400
RULE = {"name": "Golf", "query": "volkswagen golf", "fcm_token": "phone"}


def day(timestamp: float) -> str:
    return datetime.fromtimestamp(timestamp, timezone.utc).strftime("%Y-%m-%d")


class World:
    """A shop where the clock can move, with the sign-in accounts of Google."""

    def __init__(self, tmp_path, **settings):
        self.now = NOW
        self.shop = Shop(tmp_path, **settings)
        self.accounts = {UID: {"email": "Jean.Dupont+auto@gmail.com", "emailVerified": True}}
        self.google_status = 200
        self.lookups = 0
        settings_ = self.shop.settings
        entitlements = EntitlementService(
            settings_,
            client=httpx.AsyncClient(transport=httpx.MockTransport(self.shop.firestore)),
            token_provider=FakeProvider(),
            clock=lambda: self.now,
        )
        self.entitlements = self.shop.billing._entitlements = entitlements
        self.repository = Repository(settings_.database_path)
        self.app = create_app(
            settings_,
            fetcher=QueueFetcher([]),
            repository=self.repository,
            entitlements=entitlements,
            token_verifier=FakeVerifier(),
            billing=self.shop.billing,
            trial=TrialService(
                settings_,
                entitlements,
                self.shop.billing,
                client=httpx.AsyncClient(transport=httpx.MockTransport(self.lookup)),
                token_provider=FakeProvider(),
                clock=lambda: self.now,
            ),
        )

    def lookup(self, request: httpx.Request) -> httpx.Response:
        assert request.url.path == "/v1/projects/demo-project/accounts:lookup"
        self.lookups += 1
        account = self.accounts.get(json.loads(request.content)["localId"][0])
        return httpx.Response(self.google_status, json={"users": [account]} if account else {})

    def plan(self, uid: str = UID) -> str:
        return asyncio.run(self.entitlements.plan_for(uid))


def start(client: TestClient, uid: str = UID) -> httpx.Response:
    return client.post("/v1/account/trial", headers={**HEADERS, "Authorization": f"Bearer {uid}"})


def add_rule(client: TestClient, uid: str = UID, **changes) -> httpx.Response:
    return client.post("/v1/alerts", json={**RULE, **changes}, headers={**HEADERS, "Authorization": f"Bearer {uid}"})


def test_trial_gives_pro_for_fourteen_days_then_stops(tmp_path):
    world = World(tmp_path, trials_run_until="2020-01-01", entitlement_cache_seconds=3600)
    with TestClient(world.app) as client:
        assert add_rule(client).status_code == 403
        given = start(client)
        assert given.json() == {"trial_ends_at_ms": int((NOW + 14 * DAY) * 1000), "open_ended": False}
        # The refusal kept in memory a moment ago is forgotten at once.
        assert add_rule(client).status_code == 201

        world.now += 5 * DAY
        assert start(client).json() == given.json()
        assert world.lookups == 1

        world.now = NOW + 14 * DAY - 10
        assert world.plan() == "PRO"
        # The plan is kept in memory for an hour, but never past the end.
        world.now += 11
        assert world.plan() == "FREE"
        assert add_rule(client).status_code == 403
        assert start(client).json() == given.json()


def test_trials_go_on_while_pro_is_not_for_sale(tmp_path):
    world = World(tmp_path)
    with TestClient(world.app) as client:
        assert start(client).json()["open_ended"] is True
        world.now += 60 * DAY
        assert world.plan() == "PRO"
        assert start(client).json() == {"trial_ends_at_ms": int((NOW + 14 * DAY) * 1000), "open_ended": True}


def test_opening_sales_announces_the_end_to_everybody(tmp_path):
    opened = NOW + 60 * DAY
    world = World(tmp_path, trials_run_until=day(opened + 8 * DAY))
    world.now = opened
    old_end = datetime.fromtimestamp(NOW + 14 * DAY, timezone.utc).isoformat()
    world.shop.firestore.users[UID] = {"trialEndsAt": {"timestampValue": old_end}}
    world.accounts["late"] = {"email": "late@example.org", "emailVerified": True}
    with TestClient(world.app) as client:
        shown = start(client).json()
        assert shown["open_ended"] is False
        assert opened + 7 * DAY <= shown["trial_ends_at_ms"] / 1000 <= opened + 8 * DAY
        assert world.plan() == "PRO"
        # A new account keeps its own fourteen days.
        assert start(client, "late").json()["trial_ends_at_ms"] == int((opened + 14 * DAY) * 1000)
        world.now = opened + 8 * DAY + 1
        assert world.plan() == "FREE"
        assert world.plan("late") == "PRO"


def test_a_new_account_with_the_same_mailbox_finds_its_old_end_date(tmp_path):
    world = World(tmp_path, trials_run_until="2020-01-01")
    with TestClient(world.app) as client:
        first = start(client).json()
        # Account deleted, then opened again: new uid, no document, the same person.
        del world.shop.firestore.users[UID]
        world.accounts = {"again": {"email": "jeandupont@googlemail.com", "emailVerified": True}}
        world.now += 20 * DAY
        assert start(client).json()["detail"] == "account_not_found"
        assert start(client, "again").json() == first
        assert world.plan("again") == "FREE"
    # Only a fingerprint is kept.
    assert "dupont" not in str(world.shop.firestore.trial_grants).lower()


def test_mailbox_fingerprint():
    assert trial_key("A.b+x@Gmail.com") == trial_key("ab@googlemail.com")
    assert trial_key("a.b@example.org") != trial_key("ab@example.org")
    assert trial_key("a+1@example.org") == trial_key("A@example.org")


def test_no_trial_without_a_verified_address_or_an_answer_from_google(tmp_path):
    world = World(tmp_path)
    world.accounts[UID]["emailVerified"] = False
    with TestClient(world.app) as client:
        refused = start(client)
        assert (refused.status_code, refused.json()["detail"]) == (403, "email_not_verified")
        world.accounts[UID]["emailVerified"] = True
        world.google_status = 500
        assert start(client).status_code == 503
        world.google_status = 200
        world.shop.firestore.down = True
        assert start(client).status_code == 503
        world.shop.firestore.down = False
        assert client.post("/v1/account/trial", headers={"X-API-Key": "test-secret"}).status_code == 401
        assert world.shop.firestore.users == {}
        assert start(client).status_code == 200


def test_trial_can_be_closed(tmp_path):
    world = World(tmp_path, trial_days=0)
    with TestClient(world.app) as client:
        assert start(client).json()["detail"] == "trial_closed"


def test_a_paid_plan_does_not_use_up_the_trial(tmp_path):
    world = World(tmp_path)
    world.shop.firestore.users[UID] = {"plan": {"stringValue": "PRO"}}
    with TestClient(world.app) as client:
        assert start(client).json() == {"trial_ends_at_ms": None, "open_ended": False}
    assert world.shop.firestore.trial_grants == {}


def test_pro_can_be_bought_during_the_trial(tmp_path):
    world = World(tmp_path)
    with TestClient(world.app) as client:
        assert start(client).status_code == 200
        assert checkout(client).status_code == 200


def test_the_free_days_come_with_the_subscription_once_sales_are_open(tmp_path):
    world = World(tmp_path, **{**LIVE, "trials_run_until": "2020-01-01"})
    session = lambda: world.shop.stripe.last("checkout/sessions")  # noqa: E731
    with TestClient(world.app) as client:
        assert start(client).json()["detail"] == "trial_closed"
        assert checkout(client).json()["first_charge_at_ms"] == int((NOW + 14 * DAY) * 1000)
        assert session()["subscription_data[metadata][trial_key]"] == trial_key("jeandupont@gmail.com")

        # Free days already used with this mailbox: charged at once, and said so.
        root = "projects/demo-project/databases/(default)/documents"
        used = {"trialEndsAt": {"timestampValue": "2026-01-01T00:00:00Z"}}
        world.shop.firestore.trial_grants[f"{root}/trialGrants/{trial_key('jeandupont@gmail.com')}"] = used
        assert checkout(client).json()["first_charge_at_ms"] is None

        # A trial still running keeps its days.
        end = datetime.fromtimestamp(NOW + 5 * DAY, timezone.utc).isoformat()
        world.shop.firestore.users[UID]["trialEndsAt"] = {"timestampValue": end}
        assert checkout(client).json()["first_charge_at_ms"] == int((NOW + 5 * DAY) * 1000)

        world.accounts["new"] = {"email": "x@example.org", "emailVerified": False}
        assert checkout(client, "new").json()["detail"] == "email_not_verified"


def test_each_account_has_a_limited_number_of_alerts(tmp_path):
    world = World(tmp_path, alert_rules_per_user=2)
    with TestClient(world.app) as client:
        start(client)
        first = add_rule(client).json()["id"]
        assert add_rule(client).status_code == 201
        full = add_rule(client)
        assert (full.status_code, full.json()["detail"]) == (409, "alert_limit_reached")
        # A rule switched off takes no room, and changing one is always possible.
        off = add_rule(client, enabled=False).json()["id"]
        assert client.patch(f"/v1/alerts/{off}", json={"enabled": True}, headers=HEADERS).status_code == 409
        assert client.patch(f"/v1/alerts/{first}", json={"name": "Polo"}, headers=HEADERS).status_code == 200


def test_a_full_server_only_refuses_trial_accounts(tmp_path):
    world = World(tmp_path, alert_rules_trial_cap=2, trials_run_until="2020-01-01")
    users = world.shop.firestore.users
    users["paid"] = {"plan": {"stringValue": "PRO"}}
    with TestClient(world.app) as client:
        start(client)
        # Left by a trial that ended: does not take the place of somebody else.
        world.repository.create_alert(alert_rule_row({**RULE, "user_id": "gone"}))
        assert add_rule(client, "paid").status_code == 201
        assert add_rule(client).status_code == 201
        full = add_rule(client)
        assert (full.status_code, full.json()["detail"]) == (409, "alert_server_full")
        assert add_rule(client, "paid").status_code == 201


@pytest.mark.parametrize(("plan", "brands"), [("PRO", ["volkswagen"]), ("FREE", [])])
def test_ended_trials_stop_costing_requests(tmp_path, plan, brands):
    world = World(tmp_path)
    world.shop.firestore.users[UID] = {"plan": {"stringValue": plan}}
    with TestClient(world.app):
        world.repository.create_alert(alert_rule_row({**RULE, "user_id": UID}))
        service = world.app.state.runtime.service
        adapter = service._adapters["marktplaats"]
        assert asyncio.run(service._watched_brands(adapter)) == brands
