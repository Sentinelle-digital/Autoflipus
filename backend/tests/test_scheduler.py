import pytest

from app.services.scheduler import ScrapeScheduler, parse_source_intervals, split_csv
from tests.helpers import make_settings


class DummyService:
    def __init__(self):
        self.kwargs = None

    async def scrape_many(self, **kwargs):
        self.kwargs = kwargs
        return []


class RecordingService:
    def __init__(self):
        self.adapters = {"2dehands": object(), "vroom": object(), "autotrack": object()}
        self.calls = []

    async def scrape_many(self, **kwargs):
        self.calls.append(kwargs)
        return []


def test_split_csv():
    assert split_csv("") == []
    assert split_csv("2dehands, vroom ,, 2dehands.be") == ["2dehands", "vroom", "2dehands.be"]


def test_parse_source_intervals_accepts_overrides_and_rejects_invalid_values():
    assert parse_source_intervals("") == {}
    assert parse_source_intervals("2dehands:15, Vroom:60") == {"2dehands": 15, "vroom": 60}
    for invalid in ("2dehands", "2dehands:0", "2dehands:1441", "2dehands:abc", ":15"):
        with pytest.raises(ValueError):
            parse_source_intervals(invalid)


@pytest.mark.asyncio
async def test_scheduler_run_once_uses_configured_sources_countries_and_pages(tmp_path):
    settings = make_settings(
        tmp_path / "scheduler.db",
        scheduler_sources="2dehands, vroom",
        scheduler_countries="BE",
        scheduler_query="golf",
        scheduler_max_pages=2,
    )
    service = DummyService()
    scheduler = ScrapeScheduler(service, settings)

    assert await scheduler.run_once() == []
    assert service.kwargs == {
        "sources": ["2dehands", "vroom"],
        "countries": ["BE"],
        "query": "golf",
        "max_pages": 2,
    }


@pytest.mark.asyncio
async def test_scheduler_per_source_intervals_and_due_selection(tmp_path):
    settings = make_settings(
        tmp_path / "scheduler-due.db",
        scheduler_sources="2dehands, vroom, autotrack",
        scheduler_source_intervals="vroom:60, autotrack:5",
        scheduler_interval_minutes=15,
        scheduler_countries="NL",
        scheduler_max_pages=1,
    )
    clock = [1000.0]
    service = RecordingService()
    scheduler = ScrapeScheduler(service, settings, clock=lambda: clock[0])

    assert scheduler.interval_seconds("2dehands") == 900.0
    assert scheduler.interval_seconds("vroom") == 3600.0
    assert scheduler.interval_seconds("autotrack") == 300.0
    assert scheduler.due_sources() == ["2dehands", "vroom", "autotrack"]

    assert await scheduler.run_due() == []
    assert [call["sources"] for call in service.calls] == [["2dehands"], ["vroom"], ["autotrack"]]
    assert service.calls[0]["countries"] == ["NL"]
    assert scheduler.due_sources() == []

    clock[0] += 300.0
    assert scheduler.due_sources() == ["autotrack"]
    clock[0] += 600.0
    assert scheduler.due_sources() == ["2dehands", "autotrack"]
    await scheduler.run_due()
    assert [call["sources"] for call in service.calls[3:]] == [["2dehands"], ["autotrack"]]

    clock[0] += 2700.0
    assert scheduler.due_sources() == ["2dehands", "vroom", "autotrack"]


def test_scheduler_defaults_to_all_service_adapters(tmp_path):
    settings = make_settings(tmp_path / "scheduler-all.db")
    service = RecordingService()
    scheduler = ScrapeScheduler(service, settings)
    assert scheduler.configured_sources() == ["2dehands", "vroom", "autotrack"]
