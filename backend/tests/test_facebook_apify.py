import asyncio
import json

import httpx
import pytest

from app.config import Settings
from app.core.errors import FetchBlocked
from app.services.scheduler import ScrapeScheduler
from app.sources import facebook_apify
from app.sources.facebook_apify import (
    FacebookGroupsApifyAdapter,
    FacebookMarketplaceApifyAdapter,
    parse_country_urls,
    parse_km_text,
    price_from_text,
    split_brand_model,
)
from app.sources.registry import build_adapters, resolve_adapter
from app.services.firestore_sync import build_listing_document

MARKETPLACE_ITEMS = [
    {
        "id": "111",
        "listingUrl": "https://www.facebook.com/marketplace/item/111/",
        "marketplace_listing_title": "2016 Volkswagen Golf 1.6 TDI",
        "custom_sub_titles_with_rendering_flags": [{"subtitle": "145K km"}],
        "listing_price": {"amount": "8950.00", "formatted_amount": "8 950 €", "currency": "EUR"},
        "location": {"reverse_geocode": {"city": "Bruxelles", "state": "BRU"}},
        "primary_listing_photo": {"image": {"uri": "https://img.example/111.jpg"}},
        "marketplace_listing_seller": {"name": "Karim"},
        "is_sold": False,
        "is_live": True,
    },
    {"id": "222", "marketplace_listing_title": "2012 BMW 320d", "is_sold": True},
]

GROUP_POSTS = [
    {
        "id": "p1",
        "url": "https://www.facebook.com/groups/autobxl/posts/p1",
        "facebookUrl": "https://www.facebook.com/groups/autobxl",
        "text": "A vendre Audi A3 Sportback 2018\n120.000 km diesel automatique\nPrix : 14 500 €",
        "user": {"name": "Samir"},
        "time": "2026-12-20T10:00:00Z",
    },
    {
        "id": "p2",
        "url": "https://www.facebook.com/groups/autobxl/posts/p2",
        "text": "Bonjour qui connait un bon garagiste a Anderlecht ?",
    },
]


def test_text_helpers():
    assert parse_km_text("145K km") == 145000
    assert parse_km_text("120.000 km") == 120000
    assert split_brand_model("2016 Volkswagen Golf 1.6 TDI")[0] == "Volkswagen"
    assert price_from_text("Prix : 14 500 €") == 14500
    assert parse_country_urls("BE|https://a, NL|https://b") == {"BE": ["https://a"], "NL": ["https://b"]}


def test_without_token_sources_are_not_configured():
    adapters = build_adapters(Settings())
    assert adapters["facebook_marketplace"].availability == "not_configured"
    assert adapters["facebook_groups"].availability == "not_configured"
    assert resolve_adapter(adapters, "facebook").name == "facebook_marketplace"
    with pytest.raises(FetchBlocked):
        asyncio.run(adapters["facebook_marketplace"].fetch_remote("https://x", "BE"))


def test_marketplace_items_become_listings():
    adapter = FacebookMarketplaceApifyAdapter(token="t")
    assert adapter.availability == "active"
    payload = adapter.actor_input("BE")
    assert payload["startUrls"][0]["url"].startswith("https://www.facebook.com/marketplace/")
    result = adapter.parse_search_page(json.dumps(MARKETPLACE_ITEMS), "u", "BE")
    assert len(result.listings) == 1  # sold one skipped
    listing = result.listings[0]
    assert listing.brand == "Volkswagen"
    assert listing.year == 2016
    assert listing.mileage_km == 145000
    assert listing.price == 8950.0
    assert listing.location == "Bruxelles, BRU"
    document = build_listing_document(listing.model_dump())
    assert document["sourceKind"] == "FACEBOOK_MARKETPLACE"


def test_group_posts_keep_vehicle_ads_only():
    adapter = FacebookGroupsApifyAdapter(token="t", urls="BE|https://www.facebook.com/groups/autobxl")
    assert adapter.supports("BE") and not adapter.supports("NL")
    result = adapter.parse_search_page(json.dumps(GROUP_POSTS), "u", "BE")
    assert len(result.listings) == 1
    listing = result.listings[0]
    assert listing.brand == "Audi"
    assert listing.price == 14500
    assert listing.mileage_km == 120000
    assert listing.year == 2018
    document = build_listing_document(listing.model_dump())
    assert document["sourceKind"] == "FACEBOOK_GROUPE"
    assert document["groupUrl"] == "https://www.facebook.com/groups/autobxl"


def test_groups_without_urls_are_not_configured():
    assert FacebookGroupsApifyAdapter(token="t").availability == "not_configured"


def test_fetch_remote_calls_apify_with_bearer(monkeypatch):
    seen = {}

    def handler(request: httpx.Request) -> httpx.Response:
        seen["auth"] = request.headers.get("authorization")
        seen["url"] = str(request.url)
        seen["body"] = json.loads(request.content)
        return httpx.Response(200, json=MARKETPLACE_ITEMS)

    real_client = httpx.AsyncClient
    monkeypatch.setattr(
        facebook_apify.httpx,
        "AsyncClient",
        lambda **kw: real_client(transport=httpx.MockTransport(handler), **kw),
    )
    adapter = FacebookMarketplaceApifyAdapter(token="secret-token", results_limit=5)
    text = asyncio.run(adapter.fetch_remote("u", "NL"))
    assert seen["auth"] == "Bearer secret-token"
    assert "facebook-marketplace-scraper/run-sync-get-dataset-items" in seen["url"]
    assert seen["body"]["resultsLimit"] == 5
    assert len(json.loads(text)) == 2


def test_fetch_remote_maps_refusal_to_blocked(monkeypatch):
    real_client = httpx.AsyncClient
    monkeypatch.setattr(
        facebook_apify.httpx,
        "AsyncClient",
        lambda **kw: real_client(transport=httpx.MockTransport(lambda r: httpx.Response(402)), **kw),
    )
    with pytest.raises(FetchBlocked):
        asyncio.run(FacebookMarketplaceApifyAdapter(token="t").fetch_remote("u", "BE"))


class _FakeService:
    def __init__(self, adapters):
        self.adapters = adapters


def test_scheduler_skips_unconfigured_and_throttles_paid_sources():
    settings = Settings(scheduler_interval_minutes=15)
    off = ScrapeScheduler(_FakeService(build_adapters(settings)), settings)
    assert "facebook_marketplace" not in off.configured_sources()
    assert "facebook_groups" not in off.configured_sources()

    paid = Settings(scheduler_interval_minutes=15, apify_token="t")
    on = ScrapeScheduler(_FakeService(build_adapters(paid)), paid)
    assert "facebook_marketplace" in on.configured_sources()
    assert on.interval_seconds("facebook_marketplace") >= 1800
    assert on.interval_seconds("2dehands") == 900
