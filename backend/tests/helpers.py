from __future__ import annotations

from typing import Any

from app.config import Settings
from app.core.soft_mode import SoftModeController
from app.models import Listing, ParseResult
from app.sources.base import SourceAdapter


def make_settings(db_path: Any, **overrides: Any) -> Settings:
    defaults: dict[str, Any] = {
        "database_path": str(db_path),
        "api_key": "test-secret",
        "dev_mode": False,
        "environment": "production",
        "robots_enforce": False,
        "rotate_user_agents": False,
        "jitter_seconds": 0.0,
        "rate_limit_multiplier": 1.0,
        "http_max_retries": 0,
        "retry_base_delay_seconds": 0.0,
        "max_pages_per_run": 2,
        "soft_slow_after_failures": 1,
        "soft_pause_after_failures": 2,
        "soft_cooldown_seconds": 60,
        "soft_slow_multiplier": 2.0,
        "soft_slow_duration_seconds": 30,
        "cors_origins": "",
        "plan_enforcement_enabled": False,
        "admin_token": "test-admin",
        "api_rate_limit_per_minute": 0,
    }
    defaults.update(overrides)
    return Settings(**defaults)


def make_soft(settings: Settings, clock=None) -> SoftModeController:
    kwargs: dict[str, Any] = {
        "slow_after_failures": settings.soft_slow_after_failures,
        "pause_after_failures": settings.soft_pause_after_failures,
        "cooldown_seconds": settings.soft_cooldown_seconds,
        "slow_multiplier": settings.soft_slow_multiplier,
        "slow_duration_seconds": settings.soft_slow_duration_seconds,
    }
    if clock is not None:
        kwargs["clock"] = clock
    return SoftModeController(**kwargs)


class StaticAdapter(SourceAdapter):
    """Adapter returning a fixed set of listings; tests control pagination with has_next."""

    name = "testportal"
    countries = ("BE",)
    default_country = "BE"
    min_interval_seconds = 0.0
    site_url = "https://example.test"
    category = "cars"

    def __init__(self, listings: list[Listing], has_next: bool = False):
        self._listings = listings
        self._has_next = has_next

    def build_search_url(self, country: str, page: int = 1) -> str:
        return f"{self.site_url}/search?page={page}"

    def parse_search_page(self, html: str, url: str, country: str) -> ParseResult:
        return ParseResult(
            listings=[item.model_copy() for item in self._listings],
            has_next=self._has_next,
        )


class QueueFetcher:
    """Deterministic fake fetcher: each fetch() pops the next HTML string or exception."""

    def __init__(self, responses: list[Any]):
        self._responses = list(responses)
        self.calls: list[tuple[str, dict[str, Any]]] = []
        self.robots_response: tuple[int, str] = (404, "")

    async def fetch(self, url: str, **kwargs: Any) -> str:
        self.calls.append((url, kwargs))
        if not self._responses:
            raise AssertionError(f"unexpected fetch call: {url}")
        response = self._responses.pop(0)
        if isinstance(response, BaseException):
            raise response
        return str(response)

    async def fetch_robots_text(self, url: str) -> tuple[int, str]:
        return self.robots_response

    async def aclose(self) -> None:
        return None
