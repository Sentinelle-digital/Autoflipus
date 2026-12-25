import json
import time

import httpx
import pytest
from fastapi.testclient import TestClient

from app.main import create_app
from app.services.account_deletion import AccountDeletionService
from app.services.rule_store import FirestoreRuleStore
from app.storage.repository import Repository
from tests.helpers import QueueFetcher
from tests.test_billing import HEADERS, UID, FakeProvider, FakeVerifier, Shop, send, subscription

ROOT = "projects/demo-project/databases/(default)/documents"
OTHER = "tester-2"


class FakeGoogle:
    """Sign-in accounts and Firestore documents, addressed by their full name."""

    def __init__(self, shop: Shop):
        self.shop = shop
        self.accounts = {UID, OTHER}
        self.documents: set[str] = set()
        self.rules: dict[str, dict] = {}
        self.refuse = ""
        self.steps: list[str] = []
        self.valid_since: dict[str, str] = {}

    def __call__(self, request: httpx.Request) -> httpx.Response:
        url = str(request.url)
        path = request.url.path.removeprefix("/v1/")
        if self.refuse and self.refuse in url:
            return httpx.Response(403, json={"error": {"status": "PERMISSION_DENIED"}})
        body = json.loads(request.content) if request.content else {}
        if path == "projects/demo-project/accounts:lookup":
            uid = body["localId"][0]
            return httpx.Response(200, json={"users": [{"localId": uid}]} if uid in self.accounts else {})
        if path == "projects/demo-project/accounts:update":
            self.valid_since[body["localId"]] = body["validSince"]
            return httpx.Response(200, json={"localId": body["localId"]})
        if path == "projects/demo-project/accounts:delete":
            self.steps.append("sign-in")
            self.accounts.remove(body["localId"])
            return httpx.Response(200, json={})
        if "/server_alert_rules" in path:
            return self.rule(request, body)
        if path.endswith(":listCollectionIds"):
            prefix = path.removesuffix(":listCollectionIds") + "/"
            names = {name.removeprefix(prefix).split("/")[0] for name in self.documents if name.startswith(prefix)}
            return httpx.Response(200, json={"collectionIds": sorted(names)} if names else {})
        if path == f"{ROOT}:commit":
            self.steps.append("data")
            for write in body["writes"]:
                self.documents.discard(write["delete"])
                if write["delete"].endswith("/entitlements/current"):
                    self.shop.firestore.users.pop(write["delete"].split("/")[-3], None)
            return httpx.Response(200, json={})
        names = sorted(name for name in self.documents if name.startswith(path + "/"))
        # Two at a time: the service has to come back for the rest.
        return httpx.Response(200, json={"documents": [{"name": name} for name in names[:2]]} if names else {})

    def rule(self, request: httpx.Request, body: dict) -> httpx.Response:
        rule_id = request.url.path.rsplit("/", 1)[1]
        if request.method == "GET":
            return httpx.Response(200, json={})
        if request.method == "DELETE":
            self.steps.append("alert")
            self.rules.pop(rule_id)
        else:
            self.rules[rule_id] = body["fields"]
        return httpx.Response(200, json={})


class World:
    def __init__(self, tmp_path, **settings):
        self.shop = Shop(tmp_path, **settings)
        self.google = FakeGoogle(self.shop)
        shop_settings = self.shop.settings
        client = httpx.AsyncClient(transport=httpx.MockTransport(self.google))
        self.repository = Repository(shop_settings.database_path)
        rule_store = FirestoreRuleStore(
            shop_settings, self.repository, client=client, token_provider=FakeProvider()
        )
        self.app = create_app(
            shop_settings,
            fetcher=QueueFetcher([]),
            repository=self.repository,
            entitlements=self.shop.entitlements,
            token_verifier=FakeVerifier(),
            billing=self.shop.billing,
            rule_store=rule_store,
            account_deletion=AccountDeletionService(
                shop_settings,
                self.repository,
                self.shop.entitlements,
                self.shop.billing,
                rule_store,
                client=client,
                token_provider=FakeProvider(),
            ),
        )

    def add_user(self, uid: str, **fields: str) -> None:
        self.shop.firestore.users[uid] = {
            "plan": {"stringValue": "PRO"},
            **{key: {"stringValue": value} for key, value in fields.items()},
        }
        user = f"{ROOT}/users/{uid}"
        self.google.documents |= {user, f"{user}/entitlements/current", f"{user}/creditPurchases/cs_1"}
        self.google.documents |= {f"{user}/vehicles/v{index}" for index in range(5)}

    def of(self, uid: str) -> set[str]:
        return {name for name in self.google.documents if f"/users/{uid}" in name}


def wait_ready(client: TestClient) -> None:
    for _ in range(200):
        if client.get("/health").json()["alert_rules"] == "ready":
            return
    raise AssertionError("alert rules not ready")


def add_alert(client: TestClient, uid: str) -> None:
    headers = {**HEADERS, "Authorization": f"Bearer {uid}"}
    created = client.post("/v1/alerts", json={"name": "Golf", "fcm_token": "push"}, headers=headers)
    assert created.status_code == 201


def test_deletion_erases_everything_of_this_account_only(tmp_path):
    world = World(tmp_path)
    world.add_user(UID, stripeTestCustomerId="cus_1", billingProvider="stripe")
    world.add_user(OTHER)
    others = world.of(OTHER)
    stripe = world.shop.stripe
    stripe.sessions = [{"id": "cs_0", "status": "open"}]
    stripe.subscriptions = [subscription(), {**subscription(app="other-shop"), "id": "sub_2"}]
    with TestClient(world.app) as client:
        wait_ready(client)
        add_alert(client, UID)
        add_alert(client, UID)
        add_alert(client, OTHER)
        assert client.delete("/v1/account", headers=HEADERS).status_code == 204

        assert world.of(UID) == set()
        assert world.of(OTHER) == others
        assert world.google.accounts == {OTHER}
        assert [rule["userId"]["stringValue"] for rule in world.google.rules.values()] == [OTHER]
        assert world.repository.list_alerts(limit=10, offset=0)[1] == 1
        assert [item["status"] for item in stripe.subscriptions] == ["canceled", "active"]
        assert stripe.sessions[0]["status"] == "expired"
        assert world.google.steps[-1] == "sign-in"

        # Stripe then reports the cancellation, or a late payment: nothing is written back.
        assert send(client, subscription("canceled")).json() == {"updated": False}
        late = {**subscription(), "id": "cs_1", "mode": "payment", "payment_status": "paid"}
        late["metadata"] = {**late["metadata"], "credits": "20"}
        assert send(client, late, "checkout.session.completed").json() == {"updated": False}
        assert UID not in world.shop.firestore.users

        # The answer was lost on the way: asking again is not an error.
        assert client.delete("/v1/account", headers=HEADERS).status_code == 204


def test_deletion_needs_a_signed_in_account(tmp_path):
    world = World(tmp_path)
    world.add_user(UID)
    with TestClient(world.app) as client:
        wait_ready(client)
        assert client.delete("/v1/account", headers={"X-API-Key": "test-secret"}).status_code == 401
        assert client.delete("/v1/account", headers={**HEADERS, "Authorization": "Bearer bad"}).status_code == 401
        assert client.delete("/v1/account").status_code == 401
    assert world.of(UID) and UID in world.google.accounts


@pytest.mark.parametrize("refused", ["accounts:lookup", "server_alert_rules/", ":commit"])
def test_a_refused_step_keeps_the_sign_in_so_that_a_new_try_works(tmp_path, refused):
    world = World(tmp_path)
    world.add_user(UID, stripeTestCustomerId="cus_1")
    world.shop.stripe.subscriptions = [subscription()]
    with TestClient(world.app) as client:
        wait_ready(client)
        add_alert(client, UID)
        world.google.refuse = refused
        answer = client.delete("/v1/account", headers=HEADERS)
        assert (answer.status_code, answer.json()["detail"]) == (503, "account_deletion_failed")
        assert UID in world.google.accounts
        if refused == "accounts:lookup":
            assert world.shop.stripe.subscriptions[0]["status"] == "active"
        world.google.refuse = ""
        assert client.delete("/v1/account", headers=HEADERS).status_code == 204
    assert world.of(UID) == set() and UID not in world.google.accounts


def test_an_account_is_never_deleted_while_its_subscription_cannot_be_stopped(tmp_path):
    world = World(tmp_path)
    world.add_user(UID, stripeTestCustomerId="cus_1")
    world.add_user(OTHER, stripeCustomerId="cus_live")
    world.shop.stripe.down = True
    with TestClient(world.app) as client:
        wait_ready(client)
        assert client.delete("/v1/account", headers=HEADERS).status_code == 503
        # Paid with real money, but the server only has a test key.
        headers = {**HEADERS, "Authorization": f"Bearer {OTHER}"}
        assert client.delete("/v1/account", headers=headers).status_code == 503
    assert world.google.accounts == {UID, OTHER}
    assert world.of(UID) and world.of(OTHER)


def test_deletion_works_without_any_payment_setup(tmp_path):
    world = World(tmp_path, stripe_secret_key="", stripe_webhook_secret="")
    world.add_user(UID)
    with TestClient(world.app) as client:
        wait_ready(client)
        assert client.delete("/v1/account", headers=HEADERS).status_code == 204
    assert world.of(UID) == set() and UID not in world.google.accounts
    assert world.shop.stripe.calls == []


def test_sign_out_everywhere_closes_the_sessions_of_this_account_only(tmp_path):
    world = World(tmp_path)
    world.add_user(UID)
    before = int(time.time())
    with TestClient(world.app) as client:
        wait_ready(client)
        url = "/v1/account/sign-out-everywhere"
        assert client.post(url).status_code == 401
        assert client.post(url, headers={**HEADERS, "Authorization": "Bearer bad"}).status_code == 401
        assert world.google.valid_since == {}
        assert client.post(url, headers=HEADERS).status_code == 204
        assert list(world.google.valid_since) == [UID]
        assert before <= int(world.google.valid_since[UID]) <= time.time()
        world.google.refuse = "accounts:update"
        answer = client.post(url, headers=HEADERS)
        assert (answer.status_code, answer.json()["detail"]) == (503, "sign_out_failed")
    assert UID in world.google.accounts and world.of(UID)
