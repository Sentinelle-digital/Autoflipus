import asyncio
import hashlib
import hmac
import json
from urllib.parse import parse_qsl

import httpx
import pytest
from fastapi.testclient import TestClient

from app.core.firebase_auth import TokenVerificationError
from app.main import create_app
from app.services.billing import BillingService, InvalidSignature, verify_signature
from app.services.entitlements import EntitlementService
from tests.helpers import QueueFetcher, make_settings

NOW = 1_800_000_000.0
WEBHOOK_SECRET = "whsec_unit"
UID = "tester-1"
HEADERS = {"X-API-Key": "test-secret", "Authorization": f"Bearer {UID}"}


class FakeProvider:
    project_id = "demo-project"

    async def get_access_token(self) -> str:
        return "token"


class FakeVerifier:
    """The test token is the uid itself."""

    async def verify(self, token: str) -> str:
        if token == "bad":
            raise TokenVerificationError("invalid token")
        return token


class FakeFirestore:
    def __init__(self):
        self.users: dict[str, dict] = {}
        self.receipts: set[str] = set()
        self.trial_grants: dict[str, dict] = {}
        self.version = 0
        self.before_commit = None
        self.down = False

    def __call__(self, request: httpx.Request) -> httpx.Response:
        if self.down:
            return httpx.Response(503, json={})
        if request.url.path.endswith("/documents:commit"):
            return self.commit(json.loads(request.content)["writes"])
        if "/trialGrants/" in request.url.path:
            return httpx.Response(200, json={"fields": self.trial_grants[request.url.path.removeprefix("/v1/")]})
        uid = request.url.path.split("/users/")[1].split("/")[0]
        if request.method == "GET":
            if uid not in self.users:
                return httpx.Response(404)
            name = request.url.path.removeprefix("/v1/")
            return httpx.Response(
                200, json={"name": name, "fields": self.users[uid], "updateTime": f"v{self.version}"}
            )
        fields = json.loads(request.content)["fields"]
        assert set(request.url.params.get_list("updateMask.fieldPaths")) == set(fields)
        self.users.setdefault(uid, {}).update(fields)
        self.version += 1
        return httpx.Response(200, json={})

    def commit(self, writes: list[dict]) -> httpx.Response:
        if self.before_commit:
            action, self.before_commit = self.before_commit, None
            action()
        for write in writes:
            condition = write.get("currentDocument", {})
            if condition.get("exists") is False and write["update"]["name"] in (
                self.receipts | self.trial_grants.keys()
            ):
                return httpx.Response(409, json={"error": {"status": "ALREADY_EXISTS"}})
            if condition.get("updateTime") not in (None, f"v{self.version}"):
                return httpx.Response(400, json={"error": {"status": "FAILED_PRECONDITION"}})
        for write in writes:
            name = write["update"]["name"]
            if "/creditPurchases/" in name:
                self.receipts.add(name)
                continue
            if "/trialGrants/" in name:
                self.trial_grants[name] = write["update"]["fields"]
                continue
            user = self.users.setdefault(name.split("/users/")[1].split("/")[0], {})
            user.update(write["update"]["fields"])
            for transform in write.get("updateTransforms", []):
                if "increment" in transform:
                    total = self.credits(user) + int(transform["increment"]["integerValue"])
                    user[transform["fieldPath"]] = {"integerValue": str(total)}
        self.version += 1
        return httpx.Response(200, json={})

    @staticmethod
    def credits(user: dict) -> int:
        return int(user.get("aiCredits", {}).get("integerValue", 0))


class FakeStripe:
    def __init__(self):
        self.calls: list[tuple[str, str, dict]] = []
        self.subscriptions: list[dict] = []
        self.sessions: list[dict] = []
        self.prices: list[dict] = []
        self.configurations: list[dict] = []
        self.down = False

    def __call__(self, request: httpx.Request) -> httpx.Response:
        assert request.headers["Authorization"].startswith("Bearer sk_")
        assert request.headers["Stripe-Version"]
        data = dict(parse_qsl(request.content.decode())) if request.method == "POST" else dict(request.url.params)
        path = request.url.path.removeprefix("/v1/")
        self.calls.append((request.method, path, data))
        if self.down:
            return httpx.Response(500, json={"error": {"type": "api_error"}})
        return httpx.Response(200, json=self.answer(request.method, path, data))

    def answer(self, method: str, path: str, data: dict) -> dict:
        if path == "subscriptions":
            return {"data": [item for item in self.subscriptions if item["customer"] == data["customer"]]}
        if path == "customers":
            return {"id": "cus_1"}
        if path == "prices":
            if method == "GET":
                return {"data": self.prices}
            self.prices.append({"id": "price_1"})
            return self.prices[0]
        if path == "checkout/sessions":
            if method == "GET":
                return {"data": [item for item in self.sessions if item["status"] == "open"]}
            session = {"id": f"cs_{len(self.sessions)}", "status": "open", "url": "https://checkout.stripe.com/c/1"}
            self.sessions.append(session)
            return session
        if path.endswith("/expire"):
            next(item for item in self.sessions if item["id"] in path)["status"] = "expired"
            return {}
        if method == "DELETE" and path.startswith("subscriptions/"):
            found = next(item for item in self.subscriptions if item["id"] == path.partition("/")[2])
            found["status"] = "canceled"
            return found
        if path == "billing_portal/configurations":
            if method == "GET":
                return {"data": self.configurations}
            self.configurations.append({"id": "bpc_1", "metadata": {"app": "flipus"}})
            return self.configurations[0]
        if path == "billing_portal/sessions":
            return {"url": "https://billing.stripe.com/p/1"}
        raise AssertionError(f"unexpected Stripe call {method} {path}")

    def last(self, path: str) -> dict:
        return next(data for method, item, data in reversed(self.calls) if method == "POST" and item == path)


def subscription(status: str = "active", uid: str = UID, plan: str = "PRO", app: str = "flipus") -> dict:
    return {
        "id": "sub_1",
        "customer": "cus_1",
        "status": status,
        "metadata": {"app": app, "firebase_uid": uid, "plan": plan},
    }


class Shop:
    def __init__(self, tmp_path, **overrides):
        self.stripe = FakeStripe()
        self.firestore = FakeFirestore()
        values = {
            "plan_enforcement_enabled": True,
            "stripe_secret_key": "sk_test_unit",
            "stripe_webhook_secret": WEBHOOK_SECRET,
            "stripe_test_uids": f"{UID}, tester-2",
            "public_base_url": "https://pay.example/",
            **overrides,
        }
        settings = self.settings = make_settings(tmp_path / "billing.db", **values)
        self.entitlements = EntitlementService(
            settings,
            client=httpx.AsyncClient(transport=httpx.MockTransport(self.firestore)),
            token_provider=FakeProvider(),
        )
        self.billing = BillingService(
            settings,
            self.entitlements,
            client=httpx.AsyncClient(transport=httpx.MockTransport(self.stripe)),
            clock=lambda: NOW,
        )
        self.app = create_app(
            settings,
            fetcher=QueueFetcher([]),
            entitlements=self.entitlements,
            token_verifier=FakeVerifier(),
            billing=self.billing,
        )

    def plan(self, uid: str = UID) -> str:
        return self.firestore.users.get(uid, {}).get("plan", {}).get("stringValue", "FREE")


def sign(payload: bytes, timestamp: int = int(NOW), secret: str = WEBHOOK_SECRET) -> str:
    digest = hmac.new(secret.encode(), f"{timestamp}.".encode() + payload, hashlib.sha256).hexdigest()
    return f"t={timestamp},v1={digest}"


def send(client: TestClient, item: dict, kind: str = "customer.subscription.updated", **event) -> httpx.Response:
    payload = json.dumps({"type": kind, "livemode": False, "data": {"object": item}, **event}).encode()
    return client.post("/stripe/webhook", content=payload, headers={"Stripe-Signature": sign(payload)})


def checkout(client: TestClient, uid: str = UID, product: str = "pro_monthly") -> httpx.Response:
    headers = {**HEADERS, "Authorization": f"Bearer {uid}"}
    return client.post("/v1/billing/checkout", json={"product": product}, headers=headers)


def test_checkout_payment_and_cancellation(tmp_path):
    shop = Shop(tmp_path)
    with TestClient(shop.app) as client:
        assert client.get("/health").json()["billing"] == "test"
        opened = checkout(client)
        assert opened.status_code == 200
        assert opened.json() == {"url": "https://checkout.stripe.com/c/1", "test_mode": True}
        price = shop.stripe.last("prices")
        assert (price["unit_amount"], price["currency"], price["recurring[interval]"]) == ("1999", "eur", "month")
        session = shop.stripe.last("checkout/sessions")
        assert session["mode"] == "subscription"
        assert session["success_url"] == "https://pay.example/paiement/merci"
        assert session["subscription_data[metadata][firebase_uid]"] == UID
        # Opening the page gives nothing.
        assert shop.plan() == "FREE"

        # A second page closes the first one, and reuses the customer and the price.
        assert checkout(client).status_code == 200
        assert [item["status"] for item in shop.stripe.sessions] == ["expired", "open"]
        posts = [path for method, path, _ in shop.stripe.calls if method == "POST"]
        assert posts.count("customers") == 1 and posts.count("prices") == 1

        # Paid, but the webhook is late: no second subscription.
        shop.stripe.subscriptions = [subscription()]
        assert checkout(client).status_code == 409

        assert asyncio.run(shop.entitlements.plan_for(UID)) == "FREE"
        assert send(client, subscription(), "checkout.session.completed").json() == {"updated": True}
        assert shop.plan() == "PRO"
        # The cached Free plan is forgotten at once.
        assert asyncio.run(shop.entitlements.plan_for(UID)) == "PRO"

        portal = client.post("/v1/billing/portal", headers=HEADERS)
        assert portal.json()["url"] == "https://billing.stripe.com/p/1"
        assert shop.stripe.last("billing_portal/configurations")["features[subscription_cancel][enabled]"] == "true"

        shop.stripe.subscriptions = [subscription("canceled")]
        # An old "active" webhook arriving late changes nothing: Stripe is read again.
        assert send(client, subscription("active")).status_code == 200
        assert shop.plan() == "FREE"
        assert checkout(client).status_code == 200


@pytest.mark.parametrize(
    ("status", "plan"),
    [("trialing", "PRO"), ("past_due", "PRO"), ("incomplete", "FREE"), ("unpaid", "FREE"), ("paused", "FREE")],
)
def test_subscription_status_decides_the_plan(tmp_path, status, plan):
    shop = Shop(tmp_path)
    shop.stripe.subscriptions = [subscription(status)]
    with TestClient(shop.app) as client:
        assert send(client, subscription(status)).status_code == 200
    assert shop.plan() == plan


def test_test_mode_is_closed_to_the_public(tmp_path):
    shop = Shop(tmp_path)
    shop.stripe.subscriptions = [subscription(uid="stranger")]
    with TestClient(shop.app) as client:
        refused = checkout(client, "stranger")
        assert refused.status_code == 503
        assert refused.json()["detail"] == "billing_not_configured"
        assert send(client, subscription(uid="stranger")).json() == {"updated": False}
    assert shop.firestore.users == {}


@pytest.mark.parametrize(
    "overrides",
    [
        {"stripe_secret_key": ""},
        {"stripe_webhook_secret": ""},
        {"public_base_url": ""},
        {"stripe_secret_key": "sk_live_unit"},
        {"stripe_secret_key": "pk_test_unit"},
    ],
)
def test_billing_stays_off_without_a_complete_setup(tmp_path, overrides):
    shop = Shop(tmp_path, **overrides)
    with TestClient(shop.app) as client:
        assert client.get("/health").json()["billing"] == "off"
        assert checkout(client).status_code == 503
        assert send(client, subscription()).status_code == 503
    assert shop.stripe.calls == []


def test_live_mode_needs_the_switch_and_ignores_test_events(tmp_path):
    shop = Shop(tmp_path, stripe_secret_key="sk_live_unit", stripe_live_enabled=True, stripe_test_uids="")
    shop.stripe.subscriptions = [subscription(uid="customer-9")]
    with TestClient(shop.app) as client:
        assert client.get("/health").json()["billing"] == "live"
        assert checkout(client, "customer-8").json()["test_mode"] is False
        assert send(client, subscription(uid="customer-9")).json() == {"updated": False}
        assert send(client, subscription(uid="customer-9"), livemode=True).json() == {"updated": True}
    assert shop.plan("customer-9") == "PRO"
    assert shop.firestore.users["customer-9"]["stripeCustomerId"] == {"stringValue": "cus_1"}


def test_plan_given_by_hand_is_never_changed(tmp_path):
    shop = Shop(tmp_path)
    shop.firestore.users[UID] = {"plan": {"stringValue": "PRO"}}
    with TestClient(shop.app) as client:
        assert checkout(client).status_code == 409
        assert send(client, subscription("canceled")).json() == {"updated": False}
        assert client.post("/v1/billing/portal", headers=HEADERS).status_code == 404
    assert shop.plan() == "PRO"


def test_other_products_of_the_same_stripe_account_are_ignored(tmp_path):
    shop = Shop(tmp_path)
    shop.stripe.subscriptions = [subscription(app="other-shop")]
    shop.firestore.users[UID] = {"stripeTestCustomerId": {"stringValue": "cus_1"}}
    with TestClient(shop.app) as client:
        assert send(client, subscription(app="other-shop")).json() == {"updated": False}
        assert send(client, {"id": "sub_9", "customer": "cus_9"}).json() == {"updated": False}
        assert send(client, subscription(), "invoice.paid").json() == {"updated": False}
        # Even through a Flipus event, only Flipus subscriptions count.
        assert send(client, subscription()).json() == {"updated": True}
    assert shop.plan() == "FREE"


def test_failures_ask_stripe_to_send_the_event_again(tmp_path):
    shop = Shop(tmp_path)
    shop.stripe.subscriptions = [subscription()]
    with TestClient(shop.app) as client:
        shop.firestore.down = True
        assert send(client, subscription()).status_code == 502
        assert checkout(client).status_code == 502
        shop.firestore.down = False
        shop.stripe.down = True
        assert send(client, subscription()).status_code == 502
        shop.stripe.down = False
        assert send(client, subscription()).status_code == 200
    assert shop.plan() == "PRO"


def test_access_checks(tmp_path):
    shop = Shop(tmp_path)
    with TestClient(shop.app) as client:
        body = {"product": "pro_monthly"}
        assert client.post("/v1/billing/checkout", json=body).status_code == 401
        assert client.post("/v1/billing/checkout", json=body, headers={"X-API-Key": "test-secret"}).status_code == 401
        assert checkout(client, "bad").status_code == 401
        assert client.post("/v1/billing/checkout", json={"product": "gold"}, headers=HEADERS).status_code == 422
        payload = json.dumps({"type": "customer.subscription.updated", "data": {"object": subscription()}}).encode()
        assert client.post("/stripe/webhook", content=payload).status_code == 400
        forged = {"Stripe-Signature": sign(payload, secret="whsec_other")}
        assert client.post("/stripe/webhook", content=payload, headers=forged).status_code == 400
        assert client.post("/stripe/webhook", content=b"x" * 1_000_001).status_code == 413
        for page in ("merci", "annule", "retour"):
            assert "Flipus" in client.get(f"/paiement/{page}").text
        assert client.get("/paiement/autre").status_code == 422
    assert shop.stripe.calls == [] and shop.firestore.users == {}


def test_signature_rules():
    payload = b'{"a":1}'
    verify_signature(payload, f"{sign(payload)},v0=ignored", WEBHOOK_SECRET, NOW)
    # During a secret rotation Stripe sends one signature per secret.
    old = sign(payload, secret="whsec_old").split(",")[1]
    verify_signature(payload, f"{sign(payload)},{old}", WEBHOOK_SECRET, NOW)
    for header, now in (
        ("", NOW),
        ("t=abc,v1=00", NOW),
        (f"t={int(NOW)},v1=é", NOW),
        (sign(payload).replace("v1=", "v0="), NOW),
        (sign(payload), NOW + 301),
    ):
        with pytest.raises(InvalidSignature):
            verify_signature(payload, header, WEBHOOK_SECRET, now)
    with pytest.raises(InvalidSignature):
        verify_signature(payload + b" ", sign(payload), WEBHOOK_SECRET, NOW)
    with pytest.raises(InvalidSignature):
        verify_signature(payload, sign(payload, secret=""), "", NOW)


def paid_pack(session_id: str = "cs_pack", **overrides) -> dict:
    return {
        "id": session_id,
        "mode": "payment",
        "customer": "cus_1",
        "payment_status": "paid",
        "metadata": {"app": "flipus", "firebase_uid": UID, "credits": "20"},
        **overrides,
    }


def test_credits_are_not_sold_unless_switched_on(tmp_path):
    shop = Shop(tmp_path)
    with TestClient(shop.app) as client:
        for product in ("credits_20", "credits_60"):
            refused = checkout(client, product=product)
            assert (refused.status_code, refused.json()["detail"]) == (503, "billing_not_configured")
        assert not shop.stripe.sessions
        assert checkout(client).status_code == 200
        # A pack paid before the sale was paused is still delivered.
        assert send(client, paid_pack(), "checkout.session.completed").json() == {"updated": True}


def test_credit_packs_are_added_once_and_used_one_by_one(tmp_path):
    shop = Shop(tmp_path, stripe_credits_enabled=True)
    with TestClient(shop.app) as client:
        for product, amount, credits in (("credits_20", "499", "20"), ("credits_60", "1199", "60")):
            shop.stripe.prices.clear()
            assert checkout(client, product=product).status_code == 200
            price = shop.stripe.last("prices")
            assert price["unit_amount"] == amount and "recurring[interval]" not in price
            session = shop.stripe.last("checkout/sessions")
            assert session["mode"] == "payment" and session["metadata[credits]"] == credits
        assert client.post("/v1/billing/credits/consume", headers=HEADERS).status_code == 409

        completed = "checkout.session.completed"
        assert send(client, paid_pack(payment_status="unpaid"), completed).json() == {"updated": False}
        # Confirmed later by the bank, then sent twice by Stripe.
        confirmed = "checkout.session.async_payment_succeeded"
        assert send(client, paid_pack(), confirmed).json() == {"updated": True}
        assert send(client, paid_pack(), completed).json() == {"updated": False}
        assert shop.firestore.credits(shop.firestore.users[UID]) == 20
        assert shop.plan() == "FREE"
        assert send(client, paid_pack("cs_other"), completed).json() == {"updated": True}

        assert client.post("/v1/billing/credits/consume", headers=HEADERS).json() == {"remaining": 39}
        # A purchase landing between the read and the write is not lost.
        asyncio.run(_consume_during(shop, UID))
        assert shop.firestore.credits(shop.firestore.users[UID]) == 98


async def _consume_during(shop: Shop, uid: str) -> None:
    def purchase_lands():
        user = shop.firestore.users[uid]
        user["aiCredits"] = {"integerValue": str(shop.firestore.credits(user) + 60)}
        shop.firestore.version += 1

    shop.firestore.before_commit = purchase_lands
    assert await shop.entitlements.consume_credit(uid) == 98


def test_a_strangers_test_payment_gives_no_credits(tmp_path):
    shop = Shop(tmp_path)
    stranger = {"app": "flipus", "firebase_uid": "stranger", "credits": "60"}
    with TestClient(shop.app) as client:
        assert send(client, paid_pack(metadata=stranger), "checkout.session.completed").json() == {"updated": False}
    assert shop.firestore.users == {}
