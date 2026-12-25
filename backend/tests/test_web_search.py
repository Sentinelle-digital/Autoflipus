import httpx
from fastapi.testclient import TestClient

from app.core.errors import FetchBlocked, FetchFailed
from app.main import create_app
from app.services.entitlements import EntitlementService
from app.services.web_search import WebSearchService, web_listing
from app.sources.classifieds import ClassifiedsAdapter
from app.sources.registry import build_adapters
from tests.helpers import make_settings
from tests.test_billing import FakeFirestore, FakeProvider, FakeVerifier

ORIGIN = "https://app.flipus.be"


class Sites:
    """Answers with a saved page, an empty one, or an error."""

    def __init__(self, page):
        self.page = page
        self.errors = {}
        self.opened = []

    async def fetch(self, url, *, source, **kwargs):
        self.opened.append(url)
        if source in self.errors:
            raise self.errors[source]
        return self.page if source == "2ememain" else "<html></html>"

    async def aclose(self):
        pass


def make_client(tmp_path, page, **overrides):
    settings = make_settings(
        tmp_path / "web.db", plan_enforcement_enabled=True, cors_origins=ORIGIN, web_searches_per_minute=0, **overrides
    )
    firestore = FakeFirestore()
    firestore.users["pro"] = {"plan": {"stringValue": "PRO"}}
    entitlements = EntitlementService(
        settings, client=httpx.AsyncClient(transport=httpx.MockTransport(firestore)), token_provider=FakeProvider()
    )
    sites = Sites(page)
    app = create_app(settings, fetcher=sites, entitlements=entitlements, token_verifier=FakeVerifier())
    return TestClient(app), sites


def bearer(uid):
    return {"Authorization": f"Bearer {uid}", "Origin": ORIGIN}


def test_a_signed_in_browser_needs_no_key(tmp_path, fixture_html):
    client, _ = make_client(tmp_path, fixture_html("classifieds.html"))
    with client:
        assert client.get("/v1/web/search?q=golf").status_code == 401
        assert client.get("/v1/web/search?q=golf", headers=bearer("bad")).status_code == 401
        wrong_key = {**bearer("pro"), "X-API-Key": "wrong"}
        assert client.get("/v1/web/search?q=golf", headers=wrong_key).status_code == 401
        answer = client.get("/v1/web/search?q=golf", headers=bearer("pro"))
        assert answer.status_code == 200
        assert answer.headers["access-control-allow-origin"] == ORIGIN
        # The operator route keeps its own secret.
        # Nothing opens beyond the routes of the web app.
        assert client.post("/v1/scrape", json={}, headers=bearer("pro")).status_code == 401
        assert client.get("/v1/listings", headers=bearer("pro")).status_code == 401
        assert client.get("/v1/alerts", headers=bearer("pro")).status_code == 200


def test_the_preflight_of_the_browser_is_accepted_for_the_web_app_only(tmp_path):
    client, _ = make_client(tmp_path, "")
    asked = {"Access-Control-Request-Method": "PATCH", "Access-Control-Request-Headers": "authorization"}
    with client:
        assert client.options("/v1/alerts/1", headers={"Origin": ORIGIN, **asked}).status_code == 200
        assert client.options("/v1/alerts/1", headers={"Origin": "https://evil.example", **asked}).status_code == 400


def test_refusals_of_the_rate_limit_can_be_read_by_the_browser(tmp_path):
    client, _ = make_client(tmp_path, "", api_rate_limit_per_minute=1)
    with client:
        client.get("/v1/web/search", headers=bearer("pro"))
        refused = client.get("/v1/web/search", headers=bearer("pro"))
        assert refused.status_code == 429
        assert refused.headers["access-control-allow-origin"] == ORIGIN


def test_search_reads_each_site_once_and_saves_nothing(tmp_path, fixture_html):
    client, sites = make_client(tmp_path, fixture_html("classifieds.html"))
    with client:
        first = client.get("/v1/web/search?q=Golf%20GTI", headers=bearer("pro")).json()
        assert first["items"] and first["total"] == len(first["items"])
        assert "https://www.2ememain.be/l/autos/q/golf+gti/" in sites.opened
        assert "https://www.viabovag.nl/auto/merk-volkswagen/model-golf" in sites.opened
        opened = len(sites.opened)
        assert client.get("/v1/web/search?q=golf%20gti", headers=bearer("pro")).json()["total"] == first["total"]
        assert len(sites.opened) == opened
        assert "sellerName" not in first["items"][0] and "sellerPhone" not in first["items"][0]
        # A saved advert would no longer trigger an alert.
        assert client.app.state.runtime.repository.stats()["listings_active"] == 0


def test_country_and_filters(tmp_path, fixture_html):
    client, sites = make_client(tmp_path, fixture_html("classifieds.html"))
    with client:
        items = client.get("/v1/web/search?q=auto&country=BE", headers=bearer("pro")).json()["items"]
        assert not any("marktplaats" in url or "viabovag" in url for url in sites.opened)
        priced = sorted(item["price"] for item in items if item["price"])
        cheap = client.get(f"/v1/web/search?q=auto&country=BE&max_price={priced[0]}", headers=bearer("pro")).json()
        assert cheap["total"] == priced.count(priced[0])


def test_one_broken_site_does_not_hide_the_others(tmp_path, fixture_html):
    client, sites = make_client(tmp_path, fixture_html("classifieds.html"))
    sites.errors["marktplaats"] = FetchBlocked("marktplaats", "u", 403, "refused")
    sites.errors["viabovag"] = FetchFailed("viabovag", "u", "HTTP 404")
    with client:
        body = client.get("/v1/web/search?q=golf", headers=bearer("pro")).json()
        status = {source["source"]: source["status"] for source in body["sources"]}
        assert body["items"]
        assert status["2ememain"] == "ok" and status["marktplaats"] == "unavailable" and status["viabovag"] == "ok"


def test_the_free_plan_has_the_limits_of_the_phone_app(tmp_path, fixture_html):
    client, _ = make_client(tmp_path, fixture_html("classifieds.html"))
    with client:
        for number in range(5):
            body = client.get(f"/v1/web/search?q=golf%20{number}", headers=bearer("free")).json()
            assert len(body["items"]) <= 10 and body["searches_left"] == 4 - number
        # The same search again, with another filter, is not a new one.
        assert client.get("/v1/web/search?q=golf%201&max_price=9000", headers=bearer("free")).status_code == 200
        refused = client.get("/v1/web/search?q=audi", headers=bearer("free"))
        assert (refused.status_code, refused.json()["detail"]) == (403, "daily_searches_reached")
        assert client.get("/v1/web/search?q=audi", headers=bearer("pro")).status_code == 200


def test_an_alert_made_in_the_browser_reaches_the_phone_of_the_account(tmp_path):
    from app.models import Listing

    class Phone:
        def __init__(self):
            self.tokens = []

        async def send_fcm(self, token, payload):
            self.tokens.append((token, payload["alert"]["name"]))

    phone = Phone()
    settings = make_settings(tmp_path / "phone.db")
    with TestClient(create_app(settings, fetcher=Sites(""), alert_notifier=phone)) as client:
        key = {"X-API-Key": "test-secret"}

        def alert(name, user, **more):
            client.post("/v1/alerts", json={"name": name, "query": name, "user_id": user, **more}, headers=key)

        alert("golf", "me")
        alert("audi", "me", fcm_token="my-phone")
        alert("golf", "somebody-else")
        listing = Listing(source="2ememain", source_listing_id="m1", country="BE", url="https://x.be/1", title="VW golf")
        client.portal.call(client.app.state.runtime.alerts.on_listing_created, listing)
    assert phone.tokens == [("my-phone", "golf")]


async def test_a_slow_site_is_reported_and_kept_for_later(tmp_path, fixture_html):
    import asyncio

    release = asyncio.Event()

    class Slow(Sites):
        async def fetch(self, url, **kwargs):
            await release.wait()
            return await super().fetch(url, **kwargs)

    from app.storage.repository import Repository
    from tests.helpers import make_soft

    settings = make_settings(tmp_path / "slow.db")
    adapters = {"2ememain": build_adapters()["2ememain"]}
    repository = Repository(settings.database_path)
    sites = Slow(fixture_html("classifieds.html"))
    service = WebSearchService(adapters, repository, sites, make_soft(settings), timeout_seconds=0.05)
    first = await service.search("golf")
    assert first["sources"][0]["status"] == "busy" and not first["items"]
    release.set()
    second = await service.search("golf")
    assert second["items"] and len(sites.opened) == 1
    await service.aclose()
    repository.close()


def test_position_and_model_of_an_advert():
    adapter = ClassifiedsAdapter(name="2ememain", site_url="https://x.be", search_path="/l/autos/", country="BE")
    raw = {
        "itemId": "m1", "title": "VW Golf GTI 2.0", "vipUrl": "/v/autos/m1-golf",
        "location": {"cityName": "Gent", "latitude": 51.0543, "longitude": 3.7174},
    }
    item = web_listing(adapter._parse_listing(raw, "BE").model_dump())
    assert (item["lat"], item["lon"], item["location"]) == (51.054, 3.717, "Gent")
    assert (item["brandKey"], item["modelKey"]) == ("volkswagen", "golf gti")
