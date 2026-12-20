from __future__ import annotations

import inspect
from dataclasses import dataclass
from typing import Any

from .config import Settings, get_settings
from .core.http import HttpFetcher
from .core.rate_limit import RateLimiter
from .core.robots import RobotsService
from .core.soft_mode import SoftModeController
from .services.scraper_service import ScrapeService
from .sources.registry import build_adapters
from .storage.repository import Repository


@dataclass
class Runtime:
    settings: Settings
    repository: Repository
    soft_mode: SoftModeController
    rate_limiter: RateLimiter
    robots: RobotsService
    fetcher: Any
    service: ScrapeService

    async def aclose(self) -> None:
        close = getattr(self.fetcher, "aclose", None)
        if close is not None:
            result = close()
            if inspect.isawaitable(result):
                await result
        self.repository.close()


async def _missing_robots(url: str) -> tuple[int, str]:
    return 0, ""


def build_runtime(
    settings: Settings | None = None,
    *,
    fetcher: Any = None,
    repository: Repository | None = None,
) -> Runtime:
    settings = settings or get_settings()
    repository = repository or Repository(settings.database_path)
    soft_mode = SoftModeController(
        slow_after_failures=settings.soft_slow_after_failures,
        pause_after_failures=settings.soft_pause_after_failures,
        cooldown_seconds=settings.soft_cooldown_seconds,
        slow_multiplier=settings.soft_slow_multiplier,
        slow_duration_seconds=settings.soft_slow_duration_seconds,
    )
    for state in repository.list_source_states():
        soft_mode.restore(state["source"], state)

    rate_limiter = RateLimiter(
        jitter_seconds=settings.jitter_seconds,
        initial_next_allowed=repository.load_rate_limits(),
        on_update=repository.save_rate_limit,
    )
    fetcher_obj = fetcher or HttpFetcher(
        settings,
        soft_mode=soft_mode,
        rate_limiter=rate_limiter,
    )
    robots_fetch = getattr(fetcher_obj, "fetch_robots_text", None) or _missing_robots
    robots = RobotsService(
        robots_fetch,
        user_agent=settings.user_agent,
        ttl_seconds=settings.robots_cache_ttl_seconds,
        enabled=settings.robots_enforce,
    )
    set_robots = getattr(fetcher_obj, "set_robots", None)
    if set_robots is not None:
        set_robots(robots)

    service = ScrapeService(
        settings=settings,
        adapters=build_adapters(),
        repository=repository,
        fetcher=fetcher_obj,
        soft_mode=soft_mode,
    )
    return Runtime(
        settings=settings,
        repository=repository,
        soft_mode=soft_mode,
        rate_limiter=rate_limiter,
        robots=robots,
        fetcher=fetcher_obj,
        service=service,
    )
