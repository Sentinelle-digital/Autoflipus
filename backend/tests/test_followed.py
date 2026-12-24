import json

import httpx
import pytest
from fastapi.testclient import TestClient

from app.core.errors import FetchBlocked, FetchFailed
from app.main import create_app
from app.models import FollowedList
from app.services.alerts import AlertDeliveryError, AlertNotifier
from app.services.entitlements import EntitlementService
from app.services.followed import COLLECTION, FollowedAdverts, advert_price, site_of
from tests.helpers import QueueFetcher, make_settings
from tests.test_billing import FakeProvider, FakeVerifier
from tests.test_billing import FakeFirestore as BillingFirestore

HEADERS = {"X-API-Key": "test-secret", "Authorization": "Bearer pro-1"}
GOLF = "https://www.2ememain.be/v/autos/volkswagen/m1-golf"
AUDI = "https://www.marktplaats.nl/v/auto-s/audi/m2-a3"


class Firestore(BillingFirestore):
    def document(self, request, path):
        answer = super().document(request, path)
        # The real one answers an empty page for a collection without documents.
        return httpx.Response(200, json={}) if answer.status_code == 404 and "/" not in path else answer

    def commit(self, writes):
        for write in writes:
            if "delete" in write:
                self.documents.pop(write["delete"].partition("/documents/")[2], None)
        writes = [write for write in writes if "update" in write]
        return super().commit(writes) if writes else httpx.Response(200, json={})


class Site:
    """Advert pages by address: a price, or the error the site answers."""

    def __init__(self):
        self.pages = {GOLF: 12_000, AUDI: 9_000}
        self.opened = []

    async def fetch(self, url, **kwargs):
        self.opened.append(url)
        answer = self.pages[url]
        if isinstance(answer, Exception):
            raise answer
        return page(answer)


class Phone:
    def __init__(self):
        self.notices = []
        self.error = ""

    async def send_fcm(self, token, payload):
        if self.error:
            raise AlertDeliveryError(self.error)
        self.notices.append((token, payload["notice"]))


def page(price):
    offer = json.dumps({"@type": "Product", "offers": {"price": f"{price:.2f}", "priceCurrency": "EUR"}})
    return f'<html><script type="application/ld+json">{offer}</script></html>'


def gone(reason="HTTP 404"):
    return FetchFailed("2ememain", GOLF, reason)


def wanted(*adverts, language="fr"):
    return FollowedList(
        fcm_token="phone",
        language=language,
        adverts=[{"url": url, "title": title, "price": price} for url, title, price in adverts],
    )


class World:
    def __init__(self, tmp_path):
        self.now = 1_800_000_000.0
        self.firestore = Firestore()
        for uid in ("pro-1", "pro-2"):
            self.firestore.users[uid] = {"plan": {"stringValue": "PRO"}}
        self.settings = make_settings(
            tmp_path / "followed.db",
            plan_enforcement_enabled=True,
            alert_rules_firestore_enabled=True,
            entitlement_cache_seconds=0,
        )
        self.entitlements = EntitlementService(
            self.settings,
            client=httpx.AsyncClient(transport=httpx.MockTransport(self.firestore)),
            token_provider=FakeProvider(),
        )
        self.site, self.phone = Site(), Phone()
        self.followed = self.start()

    def start(self):
        """The server after a deployment: its memory and its disk are empty."""
        return FollowedAdverts(
            self.settings, self.entitlements, self.site, self.phone, clock=lambda: self.now
        )

    async def check(self, hours=4.0):
        self.now += hours * 3600
        self.site.opened.clear()
        await self.followed.check_due()


@pytest.mark.asyncio
async def test_a_drop_is_announced_once_even_after_a_restart(tmp_path):
    world = World(tmp_path)
    await world.followed.restore()
    answer = await world.followed.replace("pro-1", wanted((GOLF, "Golf 7", 12_000)))
    assert answer == [{"url": GOLF, "price": 12_000, "watched": False}]
    await world.check()
    assert world.phone.notices == []
    assert (await world.followed.replace("pro-1", wanted((GOLF, "Golf 7", 12_000))))[0]["watched"]

    world.site.pages[GOLF] = 11_500
    world.followed = world.start()
    await world.followed.restore()
    await world.check()
    assert world.phone.notices == [
        (
            "phone",
            {
                "title": "Baisse de prix sur une annonce suivie",
                "body": "Golf 7 : 12 000 € → 11 500 € (−500 €)",
                "url": GOLF,
            },
        )
    ]
    # The phone still sends the old price of its stock.
    assert (await world.followed.replace("pro-1", wanted((GOLF, "Golf 7", 12_000))))[0]["price"] == 11_500
    world.followed = world.start()
    await world.followed.restore()
    await world.check()
    assert len(world.phone.notices) == 1


@pytest.mark.asyncio
async def test_a_page_followed_by_two_people_is_opened_once_and_sites_are_read_slowly(tmp_path):
    world = World(tmp_path)
    await world.followed.restore()
    other = GOLF + "-2"
    world.site.pages[other] = 5_000
    await world.followed.replace("pro-1", wanted((GOLF, "Golf", 13_000), (other, "Polo", 5_000), (AUDI, "A3", 9_000)))
    await world.followed.replace("pro-2", wanted((GOLF, "Golf", 13_000), language="nl"))
    await world.check()
    assert len(world.site.opened) == 2 and AUDI in world.site.opened
    await world.check(hours=10 / 3600)
    assert world.site.opened == []
    await world.check(hours=30 / 3600)
    assert len(world.site.opened) == 1
    await world.check(hours=1)
    assert world.site.opened == []
    assert {notice["title"] for _, notice in world.phone.notices} == {
        "Baisse de prix sur une annonce suivie",
        "Prijsdaling op een gevolgde advertentie",
    }


@pytest.mark.asyncio
async def test_a_removed_advert_is_confirmed_before_it_is_announced(tmp_path):
    world = World(tmp_path)
    await world.followed.restore()
    await world.followed.replace("pro-1", wanted((GOLF, "Golf", 12_000)))
    world.site.pages[GOLF] = gone()
    await world.check()
    assert world.phone.notices == []
    await world.check(hours=0.6)
    await world.check()
    assert [notice["title"] for _, notice in world.phone.notices] == ["Annonce suivie retirée"]


@pytest.mark.asyncio
async def test_errors_never_announce_anything_and_a_blocking_site_is_left_alone(tmp_path):
    world = World(tmp_path)
    await world.followed.restore()
    await world.followed.replace("pro-1", wanted((GOLF, "Golf", 12_000), (AUDI, "A3", 9_000)))
    world.site.pages[GOLF] = FetchBlocked("2ememain", GOLF, 403, "access denied by source")
    world.site.pages[AUDI] = gone("HTTP 500")
    for _ in range(3):
        await world.check()
    assert AUDI in world.site.opened
    await world.check(hours=3.5)
    assert GOLF not in world.site.opened
    assert world.phone.notices == []
    answer = await world.followed.replace("pro-1", wanted((GOLF, "Golf", 12_000)))
    assert not answer[0]["watched"]


@pytest.mark.asyncio
async def test_a_push_that_failed_is_sent_at_the_next_check(tmp_path):
    world = World(tmp_path)
    await world.followed.restore()
    await world.followed.replace("pro-1", wanted((GOLF, "Golf", 13_000)))
    world.phone.error = "FCM HTTP 503"
    await world.check()
    world.phone.error = ""
    await world.check(hours=0.6)
    assert len(world.phone.notices) == 1


@pytest.mark.asyncio
async def test_nothing_is_opened_for_an_account_back_on_the_free_plan(tmp_path):
    world = World(tmp_path)
    await world.followed.restore()
    await world.followed.replace("pro-1", wanted((GOLF, "Golf", 13_000)))
    world.firestore.users["pro-1"] = {}
    await world.check()
    assert world.site.opened == [] and world.phone.notices == []


@pytest.mark.asyncio
async def test_a_deleted_account_leaves_nothing_behind(tmp_path):
    world = World(tmp_path)
    await world.followed.restore()
    for uid in ("pro-1", "pro-2"):
        await world.followed.replace(uid, wanted((GOLF, "Golf", 13_000)))
    await world.followed.forget("pro-1")
    assert list(world.firestore.documents) == [f"{COLLECTION}/pro-2"]
    await world.followed.replace("pro-2", wanted())
    assert world.firestore.documents == {} and world.followed.count == 0


def test_route_needs_an_account_and_a_plan_but_always_accepts_to_stop(tmp_path):
    world = World(tmp_path)
    settings = world.settings.model_copy(update={"alert_rules_firestore_enabled": False})
    app = create_app(
        settings, fetcher=QueueFetcher([]), entitlements=world.entitlements, token_verifier=FakeVerifier()
    )
    body = {"fcm_token": "phone", "adverts": [{"url": GOLF, "price": 9000}, {"url": "https://evil.test/a"}]}
    with TestClient(app) as client:
        assert client.put("/v1/account/followed", json=body, headers={"X-API-Key": "test-secret"}).status_code == 401
        answer = client.put("/v1/account/followed", json=body, headers=HEADERS)
        assert answer.status_code == 200
        assert [advert["url"] for advert in answer.json()["adverts"]] == [GOLF]
        free = {**HEADERS, "Authorization": "Bearer free-1"}
        assert client.put("/v1/account/followed", json=body, headers=free).status_code == 403
        assert client.put("/v1/account/followed", json={}, headers=free).json() == {"adverts": []}
        assert client.get("/health").json()["followed_adverts"] == 1


@pytest.mark.parametrize(
    "url",
    [
        "http://www.2ememain.be/v/m1",
        "https://www.2ememain.be:8443/v/m1",
        "https://www.2ememain.be@10.0.0.1/v/m1",
        "https://2ememain.be.evil.test/v/m1",
        "https://169.254.169.254/latest",
        "https://www.2ememain.be:port/v",
        "https://www.2ememain.be/",
        "nothing",
    ],
)
def test_other_addresses_are_never_opened(url):
    assert site_of(url) is None


@pytest.mark.parametrize(
    ("html", "price"),
    [
        (page(12_500), 12_500),
        ('<script type="application/ld+json">{"price": "12.500"}</script>', 12_500),
        ('<meta property="product:price:amount" content="8 950,00">', 8_950),
        ('<span itemprop="price" content="7450">', 7_450),
        ('<script type="application/ld+json">{"price": 1}</script>', None),
        ("<p>12.500 €</p>", None),
    ],
)
def test_price_of_a_page(html, price):
    assert advert_price(html) == price


def test_a_tap_on_the_push_opens_the_advert():
    notice = {"title": "t", "body": "b"}
    assert AlertNotifier.fcm_message("phone", {"notice": {**notice, "url": GOLF}})["message"]["data"] == {"url": GOLF}
    assert "data" not in AlertNotifier.fcm_message("phone", {"notice": notice})["message"]
