from __future__ import annotations

from typing import Any

from app.config import Settings
from app.core.soft_mode import SoftModeController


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
