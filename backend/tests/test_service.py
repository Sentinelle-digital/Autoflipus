from datetime import datetime, timezone

import pytest

from app.core.errors import FetchBlocked, RobotsDisallowed, SourcePaused
from app.models import Listing, ListingQuery
from app.services.scraper_service import ScrapeService
from app.sources.registry import build_adapters
from app.storage.repository import Repository
from tests.helpers import QueueFetcher, StaticAdapter, make_settings, make_soft


def _portal_listing(source_listing_id, **overrides):
    data = dict(
        source="testportal",
        source_listing_id=source_listing_id,
        country="BE",
        url=f"https://example.test/listing/{source_listing_id}",
        title="Audi A4 2021 40000 km",
        brand="Audi",
        model="A4",
        year=2021,
        mileage_km=40000,
        price=25000.0,
    )
    data.update(overrides)
    return Listing(**data)


def _service(tmp_path, fetcher, fixture_html, **setting_overrides):
    settings = make_settings(tmp_path / "service.db", **setting_overrides)
    repository = Repository(settings.database_path)
    soft_mode = make_soft(settings)
    service = ScrapeService(settings, build_adapters(), repository, fetcher, soft_mode)
    return service, repository, soft_mode, settings


@pytest.mark.asyncio
async def test_scrape_source_paginates_persists_and_deduplicates(tmp_path, fixture_html):
    html = fixture_html("classifieds.html")
    fetcher = QueueFetcher([html, html])
    service, repository, soft_mode, settings = _service(tmp_path, fetcher, fixture_html, max_pages_per_run=2)
    try:
        summary = await service.scrape_source("2dehands", "BE", max_pages=2)
        assert summary.status == "ok"
        assert summary.run_id is not None
        assert summary.pages_fetched == 2
        assert summary.listings_seen == 4
        assert summary.listings_created == 2
        assert summary.listings_updated == 2
        assert summary.price_changes == 0
        assert summary.error is None

        assert len(fetcher.calls) == 2
        first_url, first_kwargs = fetcher.calls[0]
        second_url, _ = fetcher.calls[1]
        assert first_url == "https://www.2dehands.be/l/auto-s/"
        assert second_url == "https://www.2dehands.be/l/auto-s/p/2/"
        assert first_kwargs["source"] == "2dehands"
        assert first_kwargs["country"] == "BE"
        assert first_kwargs["min_interval_seconds"] == 7.0
        assert first_kwargs["interval_multiplier"] == 1.0

        items, total = repository.list_listings(ListingQuery())
        assert total == 2
        assert {item["source_listing_id"] for item in items} == {"m2478674161", "m2478643671"}

        runs = repository.list_scrape_runs(limit=10)
        assert len(runs) == 1
        assert runs[0]["status"] == "ok"
        assert runs[0]["pages_fetched"] == 2

        states = repository.list_source_states()
        assert len(states) == 1
        assert states[0]["source"] == "2dehands"
        assert states[0]["consecutive_failures"] == 0
        assert soft_mode.snapshot("2dehands")["paused"] is False
    finally:
        repository.close()


@pytest.mark.asyncio
async def test_scrape_source_applies_local_query_filter(tmp_path, fixture_html):
    fetcher = QueueFetcher([fixture_html("classifieds.html")])
    service, repository, _, _ = _service(tmp_path, fetcher, fixture_html, max_pages_per_run=1)
    try:
        summary = await service.scrape_source("2dehands", "BE", query="ford", max_pages=1)
        assert summary.status == "ok"
        assert summary.pages_fetched == 1
        assert summary.listings_seen == 1
        assert summary.listings_created == 1
        items, total = repository.list_listings(ListingQuery())
        assert total == 1
        assert items[0]["brand"] == "Ford"
    finally:
        repository.close()


@pytest.mark.asyncio
async def test_robots_disallowed_is_reported_without_soft_penalty(tmp_path):
    fetcher = QueueFetcher([RobotsDisallowed("https://www.autoscout24.be/fr/lst?atype=C", "AutoFlipBot/1.0")])
    service, repository, soft_mode, _ = _service(tmp_path, fetcher, None)
    try:
        summary = await service.scrape_source("autoscout24", "BE")
        assert summary.status == "robots_disallowed"
        assert summary.pages_fetched == 0
        assert summary.listings_created == 0
        assert "robots.txt" in (summary.error or "")
        # A robots policy refusal is not a transient failure; it must not trigger soft mode.
        assert soft_mode.snapshot("autoscout24")["consecutive_failures"] == 0
        assert soft_mode.snapshot("autoscout24")["paused"] is False
        runs = repository.list_scrape_runs()
        assert runs[0]["status"] == "robots_disallowed"
    finally:
        repository.close()


@pytest.mark.asyncio
async def test_repeated_blocks_slow_then_pause_source(tmp_path):
    blocked = FetchBlocked("2dehands", "https://www.2dehands.be/l/auto-s/", 403, "access denied by source")
    fetcher = QueueFetcher([blocked, blocked])
    service, repository, soft_mode, _ = _service(
        tmp_path,
        fetcher,
        None,
        soft_slow_after_failures=1,
        soft_pause_after_failures=2,
        soft_cooldown_seconds=300,
    )
    try:
        first = await service.scrape_source("2dehands", "BE")
        assert first.status == "blocked"
        first_health = soft_mode.snapshot("2dehands")
        assert first_health["consecutive_failures"] == 1
        assert first_health["paused"] is False
        assert first_health["interval_multiplier"] == 2.0

        second = await service.scrape_source("2dehands", "BE")
        assert second.status == "blocked"
        second_health = soft_mode.snapshot("2dehands")
        assert second_health["consecutive_failures"] == 2
        assert second_health["paused"] is True
        assert second_health["retry_after_seconds"] > 0

        third = await service.scrape_source("2dehands", "BE")
        assert third.status == "paused"
        assert third.pages_fetched == 0
        assert len(fetcher.calls) == 2
        assert repository.list_scrape_runs()[0]["status"] == "paused"
        persisted = repository.list_source_states()[0]
        assert persisted["consecutive_failures"] == 2
        assert persisted["paused_until"] > 0
    finally:
        repository.close()


@pytest.mark.asyncio
async def test_unsupported_country_and_unknown_source(tmp_path, fixture_html):
    fetcher = QueueFetcher([])
    service, repository, _, _ = _service(tmp_path, fetcher, fixture_html)
    try:
        summary = await service.scrape_source("2dehands", "DE")
        assert summary.status == "unsupported_country"
        assert summary.run_id is None
        assert "supports" in (summary.error or "")
        assert fetcher.calls == []

        summaries = await service.scrape_many(sources=["2dehands.be"], countries=["FR"], max_pages=1)
        assert len(summaries) == 1
        assert summaries[0].status == "unsupported_country"
        assert fetcher.calls == []

        with pytest.raises(ValueError, match="unknown source"):
            await service.scrape_many(sources=["unknown-source"])
    finally:
        repository.close()


@pytest.mark.asyncio
async def test_scrape_many_deduplicates_aliases_and_keeps_default_country(tmp_path, fixture_html):
    html = fixture_html("classifieds.html")
    fetcher = QueueFetcher([html, html])
    service, repository, _, _ = _service(tmp_path, fetcher, fixture_html, max_pages_per_run=1)
    try:
        summaries = await service.scrape_many(sources=["2dehands", "2dehands.be"], max_pages=1)
        assert len(summaries) == 1
        assert summaries[0].source == "2dehands"
        assert summaries[0].country == "BE"
        assert summaries[0].status == "ok"
        assert len(fetcher.calls) == 1
    finally:
        repository.close()


@pytest.mark.asyncio
async def test_soft_mode_state_is_restored_from_repository(tmp_path):
    settings = make_settings(
        tmp_path / "soft-restore.db",
        soft_slow_after_failures=1,
        soft_pause_after_failures=1,
        soft_cooldown_seconds=300,
    )
    repository = Repository(settings.database_path)
    try:
        soft_mode = make_soft(settings)
        soft_mode.record_failure("2dehands", "HTTP 403")
        repository.save_source_state("2dehands", soft_mode.snapshot("2dehands"))

        restored = make_soft(settings)
        for state in repository.list_source_states():
            restored.restore(state["source"], state)
        snapshot = restored.snapshot("2dehands")
        assert snapshot["consecutive_failures"] == 1
        assert snapshot["paused"] is True
        assert snapshot["last_error"] == "HTTP 403"
        with pytest.raises(SourcePaused):
            restored.check("2dehands")
    finally:
        repository.close()


@pytest.mark.asyncio
async def test_full_scrape_deactivates_listings_that_disappeared(tmp_path):
    old = datetime(2020, 1, 1, tzinfo=timezone.utc)
    adapter = StaticAdapter([_portal_listing("fresh")], has_next=False)
    settings = make_settings(tmp_path / "deactivate.db")
    repository = Repository(settings.database_path)
    try:
        repository.upsert_listing(
            _portal_listing(
                "gone",
                title="Audi A3 2018 90000 km",
                model="A3",
                year=2018,
                mileage_km=90000,
                price=15000.0,
                last_seen_at=old,
            )
        )
        repository.upsert_listing(
            _portal_listing(
                "gone-nl",
                country="NL",
                title="BMW X1 2019 60000 km",
                brand="BMW",
                model="X1",
                year=2019,
                mileage_km=60000,
                price=21000.0,
                last_seen_at=old,
            )
        )
        service = ScrapeService(
            settings,
            {adapter.name: adapter},
            repository,
            QueueFetcher(["<html></html>"]),
            make_soft(settings),
        )
        summary = await service.scrape_source("testportal", "BE")
        assert summary.status == "ok"
        assert summary.listings_created == 1
        assert repository.get_listing("testportal", "fresh")["is_active"] is True
        assert repository.get_listing("testportal", "gone")["is_active"] is False
        assert repository.get_listing("testportal", "gone-nl")["is_active"] is True
    finally:
        repository.close()


@pytest.mark.asyncio
async def test_partial_or_filtered_scrape_keeps_unseen_listings_active(tmp_path):
    old = datetime(2020, 1, 1, tzinfo=timezone.utc)
    cases = [
        ("paginated", True, ""),
        ("filtered", False, "Audi"),
    ]
    for label, has_next, query in cases:
        adapter = StaticAdapter([_portal_listing("fresh")], has_next=has_next)
        settings = make_settings(tmp_path / f"{label}.db", max_pages_per_run=1)
        repository = Repository(settings.database_path)
        try:
            repository.upsert_listing(
                _portal_listing(
                    "gone",
                    title="Audi A3 2018 90000 km",
                    model="A3",
                    year=2018,
                    mileage_km=90000,
                    price=15000.0,
                    last_seen_at=old,
                )
            )
            service = ScrapeService(
                settings,
                {adapter.name: adapter},
                repository,
                QueueFetcher(["<html></html>"]),
                make_soft(settings),
            )
            summary = await service.scrape_source("testportal", "BE", query=query, max_pages=1)
            assert summary.status == "ok"
            assert repository.get_listing("testportal", "gone")["is_active"] is True
        finally:
            repository.close()
