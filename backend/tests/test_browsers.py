import pytest
from fastapi.testclient import TestClient

from app.main import create_app
from app.models import Listing
from app.services.alerts import AlertDeliveryError, AlertNotifier, AlertService, alert_rule_row
from app.services.browsers import COLLECTION, MAX_PER_ACCOUNT, AlertBrowsers, Browser
from app.storage.repository import Repository
from tests.helpers import QueueFetcher
from tests.test_billing import FakeVerifier
from tests.test_followed import World as FollowedWorld

DESK, LAPTOP = "desk-" + "x" * 20, "laptop-" + "x" * 20


class Push:
    def __init__(self):
        self.sent = []
        self.errors = {}

    async def send_fcm(self, token, payload):
        if token in self.errors:
            raise AlertDeliveryError(self.errors[token])
        self.sent.append((token, payload))


class World(FollowedWorld):
    def __init__(self, tmp_path):
        super().__init__(tmp_path)
        self.push = Push()
        self.repository = Repository(tmp_path / "browsers.db")
        self.browsers = AlertBrowsers(self.settings, self.entitlements)
        self.alerts = AlertService(
            self.repository, self.settings, notifier=self.push, entitlements=self.entitlements, browsers=self.browsers
        )

    def rule(self, name, uid="pro-1", token="", **fields):
        row = {"name": name, "query": "golf", "user_id": uid, "fcm_token": token, **fields}
        return self.repository.create_alert(alert_rule_row(row))

    async def publish(self, source_id="1"):
        await self.alerts.on_listing_created(
            Listing(source="marktplaats", source_listing_id=source_id, url=f"https://x.example/{source_id}",
                    title="Volkswagen Golf", country="NL", price=9000)
        )

    @property
    def told(self):
        return [token for token, _ in self.push.sent]


@pytest.mark.asyncio
async def test_each_device_is_told_once_whatever_the_number_of_searches(tmp_path):
    world = World(tmp_path)
    await world.browsers.restore()
    await world.browsers.add("pro-1", Browser(DESK, "nl"))
    await world.browsers.add("pro-1", Browser(LAPTOP))
    await world.browsers.add("pro-2", Browser("other-" + "x" * 20))
    world.rule("Golf", token="phone")
    world.rule("Golf BE + NL", token="phone")
    await world.publish()
    assert sorted(world.told) == sorted(["phone", DESK, LAPTOP])
    await world.publish()  # The same advert again.
    assert len(world.told) == 3
    texts = {token: payload["alert"]["language"] for token, payload in world.push.sent}
    assert (texts[DESK], texts[LAPTOP]) == ("nl", "fr")


@pytest.mark.asyncio
async def test_a_browser_without_any_phone_is_told_and_a_free_account_is_not(tmp_path):
    world = World(tmp_path)
    await world.browsers.restore()
    await world.browsers.add("pro-1", Browser(DESK))
    world.rule("Golf")
    world.rule("Off", enabled=False)
    await world.publish("1")
    assert world.told == [DESK]
    world.firestore.users["pro-1"]["plan"]["stringValue"] = "FREE"
    await world.publish("2")
    assert world.told == [DESK]


@pytest.mark.asyncio
async def test_a_browser_that_is_gone_is_dropped_and_another_error_keeps_it(tmp_path):
    world = World(tmp_path)
    await world.browsers.restore()
    await world.browsers.add("pro-1", Browser(DESK))
    await world.browsers.add("pro-1", Browser(LAPTOP))
    world.rule("Golf")
    world.push.errors = {DESK: "FCM HTTP 404", LAPTOP: "FCM HTTP 503"}
    await world.publish()
    assert world.browsers.of("pro-1") == [Browser(LAPTOP)]


@pytest.mark.asyncio
async def test_browsers_survive_a_restart_and_belong_to_one_account(tmp_path):
    world = World(tmp_path)
    await world.browsers.restore()
    await world.browsers.add("pro-1", Browser(DESK))
    await world.browsers.add("pro-1", Browser(DESK, "nl"))
    await world.browsers.add("pro-1", Browser(LAPTOP))
    again = AlertBrowsers(world.settings, world.entitlements)
    assert not again.ready
    await again.restore()
    assert again.of("pro-1") == [Browser(DESK, "nl"), Browser(LAPTOP)]
    await again.add("pro-2", Browser(DESK))
    assert again.of("pro-1") == [Browser(LAPTOP)]
    for index in range(MAX_PER_ACCOUNT + 2):
        await again.add("pro-1", Browser(f"browser-{index}"))
    assert len(again.of("pro-1")) == MAX_PER_ACCOUNT
    await again.forget("pro-1")
    assert again.of("pro-1") == []
    assert [path for path in world.firestore.documents if path.startswith(COLLECTION)] == [f"{COLLECTION}/pro-2"]


def test_routes(tmp_path):
    world = World(tmp_path)
    world.firestore.users["free-1"] = {"plan": {"stringValue": "FREE"}}
    app = create_app(world.settings, fetcher=QueueFetcher([]), repository=world.repository,
                     entitlements=world.entitlements, token_verifier=FakeVerifier(), alert_notifier=world.push,
                     rule_store=None)
    pro, free = {"Authorization": "Bearer pro-1"}, {"Authorization": "Bearer free-1"}
    body, url = {"token": DESK, "language": "fr"}, "/v1/account/browsers"
    with TestClient(app) as client:
        for _ in range(200):
            if client.post(f"{url}/remove", json=body, headers=pro).status_code == 204:
                break
        assert client.put(url, json=body).status_code == 401
        assert client.put(url, json=body, headers=free).status_code == 403
        assert client.post(f"{url}/test", json=body, headers=pro).status_code == 404
        assert client.put(url, json=body, headers=pro).status_code == 204
        assert client.post(f"{url}/test", json=body, headers=free).status_code == 404
        assert client.post(f"{url}/test", json=body, headers=pro).status_code == 204
        assert world.told == [DESK]
        assert client.post(f"{url}/remove", json=body, headers=free).status_code == 204
        assert client.post(f"{url}/test", json=body, headers=pro).status_code == 204
        assert client.post(f"{url}/remove", json=body, headers=pro).status_code == 204
        assert client.post(f"{url}/test", json=body, headers=pro).status_code == 404


def test_browser_message_is_data_only():
    listing = {"id": "marktplaats:1", "title": "VW Golf", "price": 9000, "url": "https://x.example/1", "imageUrl": ""}
    alert = {"name": "Golf", "language": "fr"}
    message = AlertNotifier.fcm_message("t", {"browser": True, "alert": alert, "listing": listing})["message"]
    assert "notification" not in message
    assert message["data"] == {
        "title": "Nouvelle annonce — Golf", "body": "VW Golf • 9000 €", "id": "marktplaats:1",
        "url": "https://x.example/1", "image": "",
    }
