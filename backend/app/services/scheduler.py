from __future__ import annotations

import asyncio
import logging
import time
from typing import Callable

from ..config import Settings
from ..models import ScrapeRunSummary
from .scraper_service import ScrapeService

logger = logging.getLogger(__name__)


def split_csv(value: str) -> list[str]:
    return [part.strip() for part in (value or "").split(",") if part.strip()]


def parse_source_intervals(value: str) -> dict[str, int]:
    """Parse '2dehands:15,vroom:60' (minutes per source). Invalid entries raise ValueError."""
    result: dict[str, int] = {}
    for entry in split_csv(value):
        if ":" not in entry:
            raise ValueError(f"invalid scheduler source interval '{entry}' (expected source:minutes)")
        source, raw_minutes = entry.split(":", 1)
        source = source.strip().lower()
        if not source:
            raise ValueError(f"invalid scheduler source interval '{entry}' (missing source)")
        try:
            minutes = int(raw_minutes.strip())
        except ValueError as exc:
            raise ValueError(f"invalid scheduler source interval '{entry}' (minutes must be an integer)") from exc
        if minutes < 1 or minutes > 1440:
            raise ValueError(f"invalid scheduler source interval '{entry}' (minutes must be 1..1440)")
        result[source] = minutes
    return result


class ScrapeScheduler:
    """Periodic ingestion loop with per-source intervals; runs inside the API process."""

    def __init__(
        self,
        service: ScrapeService,
        settings: Settings,
        stop_event: asyncio.Event | None = None,
        *,
        clock: Callable[[], float] = time.time,
    ):
        self._service = service
        self._settings = settings
        self._stop = stop_event or asyncio.Event()
        self._clock = clock
        self._source_intervals = parse_source_intervals(settings.scheduler_source_intervals)
        self._last_started: dict[str, float] = {}

    def stop(self) -> None:
        self._stop.set()

    def configured_sources(self) -> list[str]:
        configured = split_csv(self._settings.scheduler_sources)
        if configured:
            return configured
        adapters = getattr(self._service, "adapters", None)
        if not isinstance(adapters, dict):
            return []
        # Paid remote sources (Apify) without a token stay out of the default rotation.
        return [
            name
            for name, adapter in adapters.items()
            if not (getattr(adapter, "uses_remote_fetch", False) and getattr(adapter, "availability", "active") != "active")
        ]

    def _adapter(self, source: str):
        adapters = getattr(self._service, "adapters", None)
        return adapters.get(source.strip().lower()) if isinstance(adapters, dict) else None

    def interval_seconds(self, source: str) -> float:
        minutes = self._source_intervals.get(source.strip().lower(), int(self._settings.scheduler_interval_minutes))
        seconds = float(max(60, minutes * 60))
        # Paid sources (Apify) never run more often than their own minimum interval.
        floor = float(getattr(self._adapter(source), "min_interval_seconds", 0) or 0)
        return max(seconds, floor)

    def due_sources(self, now: float | None = None) -> list[str]:
        current = self._clock() if now is None else now
        due: list[str] = []
        for source in self.configured_sources():
            last = self._last_started.get(source)
            if last is None or current - last >= self.interval_seconds(source):
                due.append(source)
        return due

    async def run_once(self) -> list[ScrapeRunSummary]:
        """Run one full cycle for the configured sources (manual trigger or tests)."""
        return await self._service.scrape_many(
            sources=split_csv(self._settings.scheduler_sources) or None,
            countries=split_csv(self._settings.scheduler_countries),
            query=self._settings.scheduler_query,
            max_pages=max(1, self._settings.scheduler_max_pages),
        )

    async def run_due(self) -> list[ScrapeRunSummary]:
        """Run only the sources whose own interval has elapsed."""
        summaries: list[ScrapeRunSummary] = []
        for source in self.due_sources():
            self._last_started[source] = self._clock()
            try:
                runs = await self._service.scrape_many(
                    sources=[source],
                    countries=split_csv(self._settings.scheduler_countries),
                    query=self._settings.scheduler_query,
                    max_pages=max(1, self._settings.scheduler_max_pages),
                )
            except asyncio.CancelledError:
                raise
            except Exception:  # keep the scheduler alive even if one source fails
                logger.exception(
                    "scheduled_source_failed",
                    extra={"event": "scheduler_error", "source": source},
                )
                continue
            summaries.extend(runs)
        return summaries

    async def run(self) -> None:
        while not self._stop.is_set():
            try:
                await self.run_due()
            except asyncio.CancelledError:
                raise
            except Exception:  # keep the scheduler alive even if one cycle fails
                logger.exception("scheduled_cycle_failed", extra={"event": "scheduler_error"})
            try:
                await asyncio.wait_for(self._stop.wait(), timeout=30.0)
            except asyncio.TimeoutError:
                continue
