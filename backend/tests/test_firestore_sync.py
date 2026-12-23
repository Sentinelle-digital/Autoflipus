import asyncio
import json
from datetime import datetime, timezone

import httpx
import pytest
from fastapi.testclient import TestClient

from app.main import create_app
from app.models import Listing
from app.services.firestore_sync import (
    FirestoreSyncError,
    FirestoreSyncService,
    build_listing_document,
    firestore_document_id,
    firestore_value,
    firestore_fields,
)
from app.services.scraper_service import ScrapeService
from app.storage.repository import Repository
from tests.helpers import QueueFetcher, StaticAdapter, make_settings, make_soft


class FakeTokenProvider:
    def __init__(self, token: str = "firestore-access-token", project_id: str = "demo-project"):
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


def listing_row(listing_id: str = "a1") -> dict:
    return {
        "source": "2dehands",
        "source_listing_id": listing_id,
        "country": "BE",
        "url": f"https://www.2dehands.be/v/{listing_id}",
        "title": "Audi A3 2020",
        "brand": "Audi",
        "model": "A3",
        "version": "Sportback",
        "year": 2020,
        "mileage_km": 80000,
        "price": 18000.0,
        "currency": "EUR",
        "fuel": "Essence",
        "gearbox": "Manuelle",
        "body_type": "Berline",
        "location": "Bruxelles",
        "seller_type": "Dealer",
        "seller_name": "Garage Test",
        "image_url": "https://images.example/a.jpg",
        "images": ["https://images.example/a.jpg"],
        "equipment": ["GPS", "Climatisation"],
        "description": "Bel état",
        "published_label": "Aujourd'hui",
        "first_seen_at": "2026-12-20T08:00:00+00:00",
        "last_seen_at": "2026-12-20T09:00:00+00:00",
        "is_active": True,
    }


def test_firestore_value_and_document_encoding():
    assert firestore_value(None) == {"nullValue": None}
    assert firestore_value(True) == {"booleanValue": True}
    assert firestore_value(12) == {"integerValue": "12"}
    assert firestore_value(12.5) == {"doubleValue": 12.5}
    assert firestore_value("abc") == {"stringValue": "abc"}
    assert firestore_value(["a", "b"]) == {
        "arrayValue": {"values": [{"stringValue": "a"}, {"stringValue": "b"}]}
    }
    assert firestore_value([]) == {"arrayValue": {}}
    assert firestore_value({"k": 1}) == {"mapValue": {"fields": {"k": {"integerValue": "1"}}}}
    assert firestore_value({"nested": None}) == {
        "mapValue": {"fields": {"nested": {"nullValue": None}}}
    }
    assert firestore_fields({"name": "A", "count": 2}) == {
        "name": {"stringValue": "A"},
        "count": {"integerValue": "2"},
    }
    assert firestore_document_id("2dehands", "a/b c.d") == "2dehands_a_b_c.d"
    assert firestore_document_id("vroom", "   ") == "vroom"

    document = build_listing_document(listing_row())
    assert document["id"] == "2dehands:a1"
    assert document["sourceId"] == "a1"
    assert document["mileageKm"] == 80000
    assert document["powerHp"] == 0
    assert document["sellerType"] == "DEALER"
    assert document["listingUrl"] == document["url"]
    assert document["originCountry"] == "BE"
    assert document["images"] == ["https://images.example/a.jpg"]
    assert document["firstSeen"] == "2026-12-20T08:00:00+00:00"


def test_firestore_sync_payload_and_partial_failure(tmp_path):
    requests: list[httpx.Request] = []

    def handler(request: httpx.Request) -> httpx.Response:
        requests.append(request)
        assert request.method == "PATCH"
        assert request.headers["Authorization"] == "Bearer firestore-access-token"
        if request.url.path.endswith("/2dehands_bad"):
            return httpx.Response(500, json={"error": "boom"})
        return httpx.Response(200, json={"name": request.url.path})

    async def run() -> None:
        settings = make_settings(
            tmp_path / "firestore.db",
            firestore_sync_enabled=True,
            firestore_collection="autoflip_listings",
        )
        client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
        provider = FakeTokenProvider()
        service = FirestoreSyncService(settings, client=client, token_provider=provider)
        good = listing_row("a1")
        bad = listing_row("bad")
        result = await service.sync_listings([good, bad])
        assert result == {"synced": 1, "failed": 1}
        assert provider.calls == 2
        assert len(requests) == 2
        good_request = next(request for request in requests if request.url.path.endswith("/2dehands_a1"))
        url = str(good_request.url)
        assert url.startswith(
            "https://firestore.googleapis.com/v1/projects/demo-project/databases/(default)/documents/"
            "autoflip_listings/"
        )
        body = json.loads(good_request.content.decode("utf-8"))
        fields = body["fields"]
        assert fields["title"] == {"stringValue": "Audi A3 2020"}
        assert fields["year"] == {"integerValue": "2020"}
        assert fields["price"] == {"doubleValue": 18000.0}
        assert fields["isActive"] == {"booleanValue": True}
        assert fields["images"] == {
            "arrayValue": {"values": [{"stringValue": "https://images.example/a.jpg"}]}
        }
        assert fields["sellerType"] == {"stringValue": "DEALER"}

        with pytest.raises(FirestoreSyncError):
            await service.sync_listing(bad)
        await client.aclose()

    asyncio.run(run())


def test_firestore_sync_auth_failure_disabled_and_sync_all(tmp_path):
    async def run() -> None:
        settings_disabled = make_settings(tmp_path / "firestore-disabled.db")
        client = httpx.AsyncClient(transport=httpx.MockTransport(lambda request: httpx.Response(200)))
        disabled = FirestoreSyncService(settings_disabled, client=client, token_provider=FakeTokenProvider())
        assert disabled.enabled is False
        assert await disabled.sync_listings([listing_row()]) == {"synced": 0, "failed": 0}
        assert await disabled.sync_listing(listing_row()) is None
        await client.aclose()

        settings_fail = make_settings(tmp_path / "firestore-fail.db", firestore_sync_enabled=True)
        fail_client = httpx.AsyncClient(transport=httpx.MockTransport(lambda request: httpx.Response(200)))
        failing = FirestoreSyncService(settings_fail, client=fail_client, token_provider=FailingTokenProvider())
        result = await failing.sync_listings([listing_row()])
        assert result == {"synced": 0, "failed": 1}
        await fail_client.aclose()

        settings_all = make_settings(tmp_path / "firestore-all.db", firestore_sync_enabled=True)
        repository = Repository(settings_all.database_path)
        repository.upsert_listing(
            Listing(
                source="2dehands",
                source_listing_id="a1",
                country="BE",
                url="https://www.2dehands.be/v/a1",
                title="Audi A3",
                price=18000.0,
            )
        )
        repository.upsert_listing(
            Listing(
                source="vroom",
                source_listing_id="v1",
                country="BE",
                url="https://www.vroom.be/fr/v1",
                title="BMW X1",
                price=25000.0,
            )
        )
        seen_urls: list[str] = []

        def handler(request: httpx.Request) -> httpx.Response:
            seen_urls.append(str(request.url))
            return httpx.Response(200)

        all_client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
        service = FirestoreSyncService(
            settings_all,
            repository,
            client=all_client,
            token_provider=FakeTokenProvider(),
        )
        first = await service.sync_all(limit=1)
        assert first == {"synced": 1, "failed": 0}
        assert len(seen_urls) == 1
        rest = await service.sync_all(limit=None)
        assert rest == {"synced": 2, "failed": 0}
        await all_client.aclose()
        repository.close()

    asyncio.run(run())


def test_scrape_mirrors_seen_listings_to_firestore(tmp_path, fixture_html):
    requests: list[httpx.Request] = []

    def handler(request: httpx.Request) -> httpx.Response:
        requests.append(request)
        return httpx.Response(200)

    settings = make_settings(
        tmp_path / "firestore-scrape.db",
        api_key="secret-key",
        firestore_sync_enabled=True,
    )
    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    firestore = FirestoreSyncService(settings, client=client, token_provider=FakeTokenProvider())
    app = create_app(
        settings,
        fetcher=QueueFetcher([fixture_html("classifieds.html")]),
        firestore_sync=firestore,
    )
    headers = {"X-API-Key": "secret-key", "X-Admin-Token": "test-admin"}
    with TestClient(app) as test_client:
        response = test_client.post(
            "/v1/scrape",
            json={"sources": ["2dehands"], "countries": ["BE"], "max_pages": 1},
            headers=headers,
        )
        assert response.status_code == 200
        assert response.json()["runs"][0]["status"] == "ok"
        assert response.json()["runs"][0]["listings_created"] == 2
    asyncio.run(client.aclose())
    assert len(requests) == 2
    paths = {request.url.path for request in requests}
    assert any(path.endswith("/autoflip_listings/2dehands_m2478674161") for path in paths)
    assert any(path.endswith("/autoflip_listings/2dehands_m2478643671") for path in paths)


def test_full_scrape_mirrors_deactivated_listings_to_firestore(tmp_path):
    requests: list[httpx.Request] = []

    def handler(request: httpx.Request) -> httpx.Response:
        requests.append(request)
        return httpx.Response(200)

    settings = make_settings(tmp_path / "firestore-stale.db", firestore_sync_enabled=True)
    repository = Repository(settings.database_path)
    repository.upsert_listing(
        Listing(
            source="testportal",
            source_listing_id="gone",
            country="BE",
            url="https://example.test/listing/gone",
            title="Annonce disparue",
            last_seen_at=datetime(2020, 1, 1, tzinfo=timezone.utc),
        )
    )
    fresh = Listing(
        source="testportal",
        source_listing_id="fresh",
        country="BE",
        url="https://example.test/listing/fresh",
        title="Annonce visible",
    )
    adapter = StaticAdapter([fresh], has_next=False)
    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    firestore = FirestoreSyncService(settings, client=client, token_provider=FakeTokenProvider())
    service = ScrapeService(
        settings,
        {adapter.name: adapter},
        repository,
        QueueFetcher(["<html></html>"]),
        make_soft(settings),
        firestore_sync=firestore,
    )

    async def run() -> None:
        summary = await service.scrape_source("testportal", "BE")
        assert summary.status == "ok"
        await client.aclose()

    asyncio.run(run())
    repository.close()
    payloads = {
        request.url.path.rsplit("/", 1)[-1]: json.loads(request.content.decode("utf-8"))["fields"]
        for request in requests
    }
    assert set(payloads) == {"testportal_fresh", "testportal_gone"}
    assert payloads["testportal_gone"]["isActive"] == {"booleanValue": False}
    assert payloads["testportal_fresh"]["isActive"] == {"booleanValue": True}
