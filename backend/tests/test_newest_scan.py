import json
import random
import re

import pytest

from app.core.vehicle_brands import alert_brands, brands_in
from app.models import Listing
from app.runtime import build_runtime
from app.services.alerts import alert_rule_row
from app.services.newest_scan import FrontNotFound, FrontState, NewestScanner
from app.services.scheduler import ScrapeScheduler
from tests.helpers import make_settings


class FakeSite:
    """Same order as the real category pages: paid adverts, yesterday's run, then newest first."""

    def __init__(self, paid=470, partner_every=7, seed=1):
        self.rng = random.Random(seed)
        self.next_id = 2480250000
        self.paid = [self.rng.randrange(2470000000, 2479000000) for _ in range(paid)]
        self.older = sorted((self.rng.randrange(2479000000, 2479900000) for _ in range(500)), reverse=True)
        self.fresh = []
        self.publish(1200)
        self.partner_every = partner_every
        self.requests = []

    def publish(self, count):
        new = []
        for _ in range(count):
            self.next_id += self.rng.randrange(1, 40)
            new.append(self.next_id)
        self.fresh = new[::-1] + self.fresh
        return new

    def order(self):
        rows = [(f"m{n}", "DAGTOPPER") for n in self.paid]
        rest = [(f"m{n}", "NONE") for n in [*self.older, *self.fresh]]
        for index in range(0, len(rest), self.partner_every):
            rest.insert(index, (f"a{1530000000 + index}", "NONE"))
        return rows + rest

    def rows(self, page):
        self.requests.append(page)
        return self.order()[(page - 1) * 30 : page * 30] if page <= 167 else []

    async def load(self, page):
        return [
            Listing(
                source="2ememain",
                source_listing_id=item_id,
                country="BE",
                url=f"https://www.2ememain.be/v/autos/{item_id}",
                title="Volkswagen Golf 7",
                extra={"raw": {"itemId": item_id, "priorityProduct": priority}},
            )
            for item_id, priority in self.rows(page)
        ]


def ids(listings):
    return [int(item.source_listing_id[1:]) for item in listings]


@pytest.mark.asyncio
async def test_first_scan_is_silent_then_each_new_advert_is_reported_once():
    site, state = FakeSite(), FrontState()
    assert await NewestScanner(site.load, state).scan() == []
    assert len(site.requests) < 45

    for count in (0, 1, 4, 0, 29, 75, 2):
        site.requests.clear()
        new = site.publish(count)
        assert ids(await NewestScanner(site.load, state).scan()) == new
        assert len(site.requests) <= 5
    assert ids(await NewestScanner(site.load, state).scan()) == []


@pytest.mark.asyncio
@pytest.mark.parametrize("change", [1, 31, 65, 400, -1, -31, -65, -400])
async def test_paid_adverts_moving_the_front_neither_hide_nor_repeat_adverts(change):
    site, state = FakeSite(), FrontState()
    await NewestScanner(site.load, state).scan()
    if change > 0:
        site.paid += [2471000000 + n for n in range(change)]
    else:
        del site.paid[change:]
    new = site.publish(3)
    assert ids(await NewestScanner(site.load, state).scan()) == new


@pytest.mark.asyncio
async def test_deleted_newest_advert_does_not_lose_the_front():
    site, state = FakeSite(), FrontState()
    await NewestScanner(site.load, state).scan()
    del site.fresh[0]
    site.requests.clear()
    assert await NewestScanner(site.load, state).scan() == []
    assert len(site.requests) <= 3


@pytest.mark.asyncio
async def test_only_paid_adverts_is_an_error_not_a_silent_success():
    site = FakeSite(paid=6000)
    with pytest.raises(FrontNotFound):
        await NewestScanner(site.load, FrontState()).scan()


def test_brands_are_read_from_the_saved_search_text():
    assert brands_in("audi a3 sportback") == ["audi"]
    assert brands_in("Golf 7 GTI") == ["volkswagen"]
    assert brands_in("Mercedes classe A") == ["mercedes-benz"]
    assert brands_in("Citroën C3") == ["citroen"]
    assert brands_in("voitures occasion et utilitaires bonnes affaires") == []
    assert alert_brands({"brand": "BMW", "query": "golf"}) == ["bmw"]


class SiteFetcher:
    """Serves the fake site as __NEXT_DATA__ pages, like the real ones."""

    def __init__(self, sites):
        self.sites = sites
        self.urls = []

    async def fetch(self, url, **kwargs):
        self.urls.append(url)
        key = next((key for key in self.sites if url.startswith(key)), None)
        if key is None:
            from app.core.errors import FetchFailed

            raise FetchFailed(kwargs["source"], url, "HTTP 404")
        match = re.search(r"/p/(\d+)/$", url)
        listings = [
            {
                "itemId": item_id,
                "title": f"Volkswagen Golf 7 {item_id}",
                "vipUrl": f"/v/autos/volkswagen/{item_id}-golf",
                "priorityProduct": priority,
                "priceInfo": {"priceCents": int(item_id[-6:]) * 10, "priceType": "FIXED"},
                "attributes": [{"key": "constructionYear", "value": "2015"}],
            }
            for item_id, priority in self.sites[key].rows(int(match.group(1)) if match else 1)
        ]
        payload = {"props": {"pageProps": {"searchRequestAndResponse": {"listings": listings}}}}
        return f'<script id="__NEXT_DATA__" type="application/json">{json.dumps(payload)}</script>'

    async def fetch_robots_text(self, url):
        return 404, ""

    async def aclose(self):
        return None


class Notifier:
    def __init__(self):
        self.sent = []

    async def send_fcm(self, token, payload):
        self.sent.append((token, payload["listing"]["sourceId"]))


def rule(**overrides):
    return {"name": "Golf", "query": "golf", "fcm_token": "phone", "enabled": True, **overrides}


@pytest.mark.asyncio
async def test_scheduler_alerts_on_new_adverts_only_and_stays_idle_without_rules(tmp_path):
    belgium, dutch_vw = FakeSite(paid=100), FakeSite(paid=60, seed=2)
    fetcher = SiteFetcher(
        {
            "https://www.2ememain.be/l/autos/": belgium,
            "https://www.marktplaats.nl/l/auto-s/volkswagen/": dutch_vw,
        }
    )
    notifier = Notifier()
    settings = make_settings(
        tmp_path / "newest.db", scheduler_sources="2ememain,marktplaats", scheduler_interval_minutes=1
    )
    runtime = build_runtime(settings, fetcher=fetcher, alert_notifier=notifier)
    clock = [1000.0]
    scheduler = ScrapeScheduler(runtime.service, settings, clock=lambda: clock[0])
    try:
        assert await scheduler.run_due() == []
        assert fetcher.urls == []

        runtime.repository.create_alert(alert_rule_row(rule()))
        clock[0] += 60
        runs = await scheduler.run_due()
        assert [run.status for run in runs] == ["ok", "ok"]
        assert notifier.sent == []

        expected = {f"m{n}" for n in [*belgium.publish(2), *dutch_vw.publish(1)]}
        clock[0] += 60
        await scheduler.run_due()
        assert {listing for _, listing in notifier.sent} == expected

        clock[0] += 60
        await scheduler.run_due()
        assert len(notifier.sent) == 3
    finally:
        await runtime.aclose()


@pytest.mark.asyncio
async def test_unknown_brand_page_does_not_pause_the_source(tmp_path):
    settings = make_settings(tmp_path / "missing.db")
    runtime = build_runtime(settings, fetcher=SiteFetcher({}), alert_notifier=Notifier())
    try:
        runtime.repository.create_alert(alert_rule_row(rule(query="audi a3", countries=["NL"])))
        assert (await runtime.service.scan_newest("marktplaats")).status == "ok"
        assert await runtime.service.scan_newest("marktplaats") is None
        assert await runtime.service.scan_newest("2ememain") is None
        assert runtime.soft_mode.snapshot("marktplaats")["consecutive_failures"] == 0
    finally:
        await runtime.aclose()


@pytest.mark.asyncio
async def test_check_newest_uses_a_throwaway_database(tmp_path, monkeypatch):
    from app import cli

    scanned = []

    async def scan(self, source):
        scanned.append((source, [rule["query"] for rule in self._repository.list_enabled_alerts()]))
        return None

    monkeypatch.setattr("app.services.scraper_service.ScrapeService.scan_newest", scan)
    settings = make_settings(tmp_path)
    results = await cli.check_newest(settings, sources=["2ememain"], query="golf", rounds=2, pause=0)

    assert scanned == [("2ememain", ["golf"])] * 2
    assert [row["round"] for row in results] == [1, 2]
    assert not list(tmp_path.rglob("*.db"))


@pytest.mark.asyncio
async def test_scanner_keeps_few_pages_in_memory():
    site = FakeSite()
    scanner = NewestScanner(site.load, FrontState())
    await scanner.scan()
    assert len(set(site.requests)) > 10
    assert len(scanner._pages) <= 8
