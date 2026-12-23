from fastapi.testclient import TestClient

from app.config import Settings
from app.main import create_app
from tests.helpers import QueueFetcher, make_settings


def test_api_health_auth_listings_history_and_scrape(tmp_path, fixture_html):
    base_html = fixture_html("classifieds.html")
    cheaper_html = base_html.replace('"priceCents":460000', '"priceCents":445000')
    settings = make_settings(tmp_path / "api.db", api_key="secret-key", max_pages_per_run=2)
    fetcher = QueueFetcher([base_html, cheaper_html])
    app = create_app(settings, fetcher=fetcher)
    headers = {"X-API-Key": "secret-key", "X-Admin-Token": "test-admin"}

    with TestClient(app) as client:
        health = client.get("/health")
        assert health.status_code == 200
        assert health.headers.get("X-Request-ID")
        health_payload = health.json()
        assert health_payload["status"] == "ok"
        assert health_payload["database"] == "ok"
        assert health_payload["proxy_configured"] is False
        assert health_payload["auth_mode"] == "api_key"
        assert health_payload["scheduler_enabled"] is False
        assert health_payload["sources_total"] == 10
        assert client.get("/health/ready").status_code == 200

        assert client.get("/v1/sources").status_code == 401
        assert client.get("/v1/sources", headers={"X-API-Key": "wrong"}).status_code == 401

        sources = client.get("/v1/sources", headers=headers)
        assert sources.status_code == 200
        assert sources.json()["proxy_configured"] is False
        sources_by_name = {source["name"]: source for source in sources.json()["sources"]}
        assert set(sources_by_name) == {
            "2dehands",
            "2ememain",
            "autoscout24",
            "autotrack",
            "facebook_groups",
            "facebook_marketplace",
            "marktplaats",
            "mobilede",
            "viabovag",
            "vroom",
        }
        assert sources_by_name["autoscout24"]["availability"] == "robots_restricted"
        assert sources_by_name["mobilede"]["availability"] == "robots_restricted"
        assert sources_by_name["viabovag"]["availability"] == "active"
        assert sources_by_name["autotrack"]["last_successful_scrape"] is None

        scrape = client.post(
            "/v1/scrape",
            json={"sources": ["2dehands"], "countries": ["BE"], "max_pages": 1},
            headers=headers,
        )
        assert scrape.status_code == 200
        run = scrape.json()["runs"][0]
        assert run["status"] == "ok"
        assert run["source"] == "2dehands"
        assert run["country"] == "BE"
        assert run["pages_fetched"] == 1
        assert run["listings_created"] == 2
        assert run["listings_updated"] == 0
        assert run["listings_duplicates"] == 0

        listings = client.get(
            "/v1/listings",
            params={"source": "2dehands.be", "q": "ford"},
            headers=headers,
        )
        assert listings.status_code == 200
        payload = listings.json()
        assert payload["total"] == 1
        assert payload["page"] == 1
        assert payload["page_size"] == 25
        assert payload["total_pages"] == 1
        assert payload["has_next"] is False
        assert payload["has_previous"] is False
        item = payload["items"][0]
        assert item["source_listing_id"] == "m2478674161"
        assert item["brand"] == "Ford"
        assert item["price"] == 4600.0
        assert item["is_active"] is True
        # Android-aligned camelCase fields.
        required_fields = {
            "brand", "model", "version", "year", "mileageKm", "price", "currency",
            "fuel", "powerHp", "gearbox", "bodyType", "doors", "seats", "location",
            "country", "sellerType", "url", "imageUrl", "images", "source", "sourceId",
            "firstSeen", "lastSeen", "title", "description", "extra",
        }
        assert required_fields <= set(item)
        assert item["id"] == "2dehands:m2478674161"
        assert item["sourceId"] == "m2478674161"
        assert item["source"] == "2dehands"
        assert item["sourceDomain"] == "2dehands.be"
        assert item["version"] == "Clipper 1.0 Ecoboost Business Class+"
        assert item["mileageKm"] == 169628
        assert item["askingPrice"] == 4600.0
        assert item["currency"] == "EUR"
        assert item["powerHp"] == 0
        assert item["doors"] == 0 and item["seats"] == 0
        assert item["bodyType"] == "Break"
        assert item["country"] == "BE" and item["originCountry"] == "BE"
        assert item["sellerType"] == "UNKNOWN"
        assert item["url"].startswith("https://www.2dehands.be/v/")
        assert item["listingUrl"] == item["url"]
        assert item["imageUrl"] == "https://images.example/ford-medium.jpg"
        assert item["images"][0] == item["imageUrl"]
        assert "https://images.example/ford.jpg" in item["images"]
        assert item["firstSeen"] and item["lastSeen"]
        assert item["canonicalUrl"] and item["dedupHash"]
        assert isinstance(item["extra"], dict) and isinstance(item["extra"].get("raw"), dict)

        detail = client.get("/v1/listings/2dehands/m2478674161", headers=headers)
        assert detail.status_code == 200
        assert detail.json()["title"] == payload["items"][0]["title"]
        assert detail.json()["sourceId"] == "m2478674161"
        assert detail.json()["images"] == item["images"]

        history = client.get("/v1/listings/2dehands/m2478674161/history", headers=headers)
        assert history.status_code == 200
        assert [point["price"] for point in history.json()["history"]] == [4600.0]

        second_scrape = client.post(
            "/v1/scrape",
            json={"sources": ["2dehands.be"], "countries": ["BE"], "max_pages": 1},
            headers=headers,
        )
        assert second_scrape.status_code == 200
        second_run = second_scrape.json()["runs"][0]
        assert second_run["listings_created"] == 0
        assert second_run["listings_updated"] == 2
        assert second_run["price_changes"] == 1

        history = client.get("/v1/listings/2dehands/m2478674161/history", headers=headers)
        assert [point["price"] for point in history.json()["history"]] == [4600.0, 4450.0]

        runs = client.get("/v1/scrape/runs", headers=headers)
        assert runs.status_code == 200
        runs_payload = runs.json()
        assert len(runs_payload["runs"]) == 2
        assert runs_payload["total"] == 2
        assert runs_payload["has_next"] is False
        runs_page = client.get("/v1/scrape/runs", params={"limit": 1, "offset": 0}, headers=headers)
        assert runs_page.status_code == 200
        assert len(runs_page.json()["runs"]) == 1
        assert runs_page.json()["has_next"] is True
        runs_next = client.get("/v1/scrape/runs", params={"limit": 1, "offset": 1}, headers=headers)
        assert runs_next.json()["has_next"] is False
        runs_filtered = client.get("/v1/scrape/runs", params={"status": "ok"}, headers=headers)
        assert runs_filtered.json()["total"] == 2
        assert client.get("/v1/scrape/runs", params={"status": "error"}, headers=headers).json()["total"] == 0

        sources_after = client.get("/v1/sources", headers=headers).json()["sources"]
        two_dehands = next(row for row in sources_after if row["name"] == "2dehands")
        assert two_dehands["last_run_status"] == "ok"
        assert two_dehands["last_successful_scrape"] is not None

        stats = client.get("/v1/stats", headers=headers)
        assert stats.status_code == 200
        assert stats.json()["stats"]["listings_active"] == 2
        assert stats.json()["stats"]["scrape_runs_total"] == 2
        assert stats.json()["stats"]["last_successful_scrapes"]["2dehands"]
        assert {row["source"] for row in stats.json()["sources"]} >= {"2dehands", "vroom"}

        bad_source = client.post(
            "/v1/scrape",
            json={"sources": ["unknown-source"]},
            headers=headers,
        )
        assert bad_source.status_code == 400

        unsupported = client.post(
            "/v1/scrape",
            json={"sources": ["2dehands"], "countries": ["DE"], "max_pages": 1},
            headers=headers,
        )
        assert unsupported.status_code == 200
        assert unsupported.json()["runs"][0]["status"] == "unsupported_country"

        assert client.get("/v1/listings/2dehands/missing", headers=headers).status_code == 404
        assert client.get("/v1/listings/2dehands/missing/history", headers=headers).status_code == 404
        assert client.post("/v1/scrape", json={"sources": ["2dehands"]}).status_code == 401


def test_api_open_mode_when_no_api_key_is_configured(tmp_path):
    settings = make_settings(tmp_path / "open.db", api_key="", dev_mode=True)
    fetcher = QueueFetcher([])
    app = create_app(settings, fetcher=fetcher)
    with TestClient(app) as client:
        response = client.get("/v1/sources")
        assert response.status_code == 200
        assert len(response.json()["sources"]) == 10
        assert client.get("/health").json()["auth_mode"] == "development"


def test_api_production_rejects_every_request_when_no_key_is_configured(tmp_path):
    settings = make_settings(
        tmp_path / "prod.db",
        api_key="",
        dev_mode=False,
        environment="production",
    )
    app = create_app(settings, fetcher=QueueFetcher([]))
    with TestClient(app) as client:
        assert client.get("/health").status_code == 200
        for headers in ({}, {"X-API-Key": "anything"}):
            response = client.get("/v1/sources", headers=headers)
            assert response.status_code == 401
            assert response.headers.get("www-authenticate") == "ApiKey"
        assert client.post("/v1/scrape", json={"sources": ["2dehands"]}).status_code == 401


def test_api_environment_development_enables_open_dev_mode(tmp_path):
    settings = make_settings(
        tmp_path / "dev-env.db",
        api_key="",
        dev_mode=False,
        environment="development",
    )
    app = create_app(settings, fetcher=QueueFetcher([]))
    with TestClient(app) as client:
        assert client.get("/v1/sources").status_code == 200


def test_settings_dev_mode_env_aliases_and_production_default(monkeypatch):
    for key in ("AUTOFLIP_DEV_MODE", "DEV_MODE", "AUTOFLIP_ENVIRONMENT", "ENVIRONMENT", "AUTOFLIP_API_KEY"):
        monkeypatch.delenv(key, raising=False)
    default = Settings(_env_file=None)
    assert default.is_dev_mode is False
    assert default.api_key == ""

    monkeypatch.setenv("AUTOFLIP_DEV_MODE", "true")
    assert Settings(_env_file=None).is_dev_mode is True

    monkeypatch.delenv("AUTOFLIP_DEV_MODE")
    monkeypatch.setenv("ENVIRONMENT", "development")
    assert Settings(_env_file=None).is_dev_mode is True

    monkeypatch.setenv("ENVIRONMENT", "production")
    monkeypatch.setenv("AUTOFLIP_DEV_MODE", "false")
    assert Settings(_env_file=None).is_dev_mode is False


def test_api_search_latest_filters_and_pagination(tmp_path):
    from datetime import timedelta

    from app.models import Listing, utcnow
    from app.storage.repository import Repository

    settings = make_settings(tmp_path / "filters.db")
    repository = Repository(settings.database_path)
    now = utcnow()
    rows = [
        dict(
            source="2dehands", source_listing_id="a1", country="BE",
            url="https://www.2dehands.be/v/a1", title="Audi A3 2020", brand="Audi", model="A3",
            year=2020, mileage_km=80000, price=18000.0, fuel="Essence", gearbox="Manuelle",
            body_type="Berline", last_seen_at=now - timedelta(minutes=3),
        ),
        dict(
            source="2dehands", source_listing_id="a2", country="BE",
            url="https://www.2dehands.be/v/a2", title="Audi A4 2021", brand="Audi", model="A4",
            year=2021, mileage_km=45000, price=26000.0, fuel="Diesel", gearbox="Automatique",
            body_type="Break", last_seen_at=now - timedelta(minutes=2),
        ),
        dict(
            source="vroom", source_listing_id="v1", country="BE",
            url="https://www.vroom.be/fr/v1", title="BMW X1 2022", brand="BMW", model="X1",
            year=2022, mileage_km=30000, price=32000.0, fuel="Diesel", gearbox="Automatique",
            body_type="SUV", last_seen_at=now - timedelta(minutes=1),
        ),
        dict(
            source="viabovag", source_listing_id="nl1", country="NL",
            url="https://www.viabovag.nl/auto/aanbod/nl1", title="Volkswagen Golf 2018",
            brand="Volkswagen", model="Golf", year=2018, mileage_km=120000, price=12000.0,
            fuel="Essence", gearbox="Manuelle", body_type="Hatchback", seller_type="Dealer",
            last_seen_at=now - timedelta(minutes=4),
        ),
    ]
    for row in rows:
        repository.upsert_listing(Listing(**row))
    app = create_app(settings, fetcher=QueueFetcher([]), repository=repository)
    headers = {"X-API-Key": "test-secret", "X-Admin-Token": "test-admin"}

    with TestClient(app) as client:
        first_page = client.get(
            "/v1/listings",
            params={"page": 1, "page_size": 2, "sort": "price_asc"},
            headers=headers,
        )
        assert first_page.status_code == 200
        page1 = first_page.json()
        assert page1["total"] == 4
        assert page1["total_pages"] == 2
        assert page1["has_next"] is True and page1["has_previous"] is False
        assert [item["sourceId"] for item in page1["items"]] == ["nl1", "a1"]
        assert page1["items"][0]["sellerType"] == "DEALER"

        second_page = client.get(
            "/v1/listings",
            params={"page": 2, "page_size": 2, "sort": "price_asc"},
            headers=headers,
        ).json()
        assert [item["sourceId"] for item in second_page["items"]] == ["a2", "v1"]
        assert second_page["has_next"] is False and second_page["has_previous"] is True

        filtered = client.get(
            "/v1/listings",
            params={
                "brand": "audi",
                "fuel": "diesel",
                "country": "be",
                "gearbox": "automatique",
                "body_type": "break",
                "min_year": 2020,
                "max_year": 2021,
                "min_price": 20000,
                "max_price": 30000,
                "min_mileage_km": 40000,
                "max_mileage_km": 50000,
                "sort": "year_desc",
            },
            headers=headers,
        )
        assert filtered.status_code == 200
        assert [item["sourceId"] for item in filtered.json()["items"]] == ["a2"]

        by_source = client.get(
            "/v1/listings",
            params={"source": "vroom.be"},
            headers=headers,
        )
        assert [item["sourceId"] for item in by_source.json()["items"]] == ["v1"]

        latest = client.get(
            "/v1/listings/latest",
            params={"limit": 2},
            headers=headers,
        )
        assert latest.status_code == 200
        assert [item["sourceId"] for item in latest.json()["items"]] == ["v1", "a2"]
        assert latest.json()["page_size"] == 2

        latest_nl = client.get(
            "/v1/listings/latest",
            params={"limit": 5, "source": "viabovag", "country": "NL"},
            headers=headers,
        )
        assert [item["sourceId"] for item in latest_nl.json()["items"]] == ["nl1"]

        search = client.get(
            "/v1/listings/search",
            params={"q": "audi", "sort": "price_desc"},
            headers=headers,
        )
        assert search.status_code == 200
        assert [item["sourceId"] for item in search.json()["items"]] == ["a2", "a1"]
        assert client.get("/v1/listings/search", headers=headers).status_code == 422

        assert (
            client.get(
                "/v1/listings",
                params={"min_price": 20000, "max_price": 10000},
                headers=headers,
            ).status_code
            == 422
        )
        assert (
            client.get(
                "/v1/listings",
                params={"min_year": 2022, "max_year": 2020},
                headers=headers,
            ).status_code
            == 422
        )
        assert (
            client.get(
                "/v1/listings",
                params={"min_mileage_km": 50000, "max_mileage_km": 10000},
                headers=headers,
            ).status_code
            == 422
        )


def test_api_health_returns_503_when_database_is_unavailable(tmp_path, monkeypatch):
    settings = make_settings(tmp_path / "degraded.db", api_key="", dev_mode=True)
    app = create_app(settings, fetcher=QueueFetcher([]))
    with TestClient(app) as client:
        monkeypatch.setattr(app.state.runtime.repository, "ping", lambda: False)
        response = client.get("/health/ready")
        assert response.status_code == 503
        assert response.json()["status"] == "degraded"
        assert response.json()["database"] == "error"
