from __future__ import annotations

import asyncio
import random
import time
from collections import defaultdict
from typing import Awaitable, Callable


class RateLimiter:
    """Minimum-interval limiter per source with optional jitter and serialised requests."""

    def __init__(
        self,
        jitter_seconds: float = 0.0,
        *,
        clock: Callable[[], float] = time.time,
        sleep: Callable[[float], Awaitable[None]] = asyncio.sleep,
        jitter_fn: Callable[[], float] | None = None,
        initial_next_allowed: dict[str, float] | None = None,
        on_update: Callable[[str, float], None] | None = None,
    ):
        self._jitter_seconds = max(0.0, jitter_seconds)
        self._clock = clock
        self._sleep = sleep
        self._jitter_fn = jitter_fn or (
            (lambda: random.uniform(0.0, self._jitter_seconds)) if self._jitter_seconds > 0 else (lambda: 0.0)
        )
        self._locks: dict[str, asyncio.Lock] = defaultdict(asyncio.Lock)
        self._next_allowed: dict[str, float] = {
            str(source): float(value)
            for source, value in (initial_next_allowed or {}).items()
        }
        self._on_update = on_update

    def next_allowed_at(self, source: str) -> float:
        return float(self._next_allowed.get(source, 0.0))

    async def wait(self, source: str, interval_seconds: float) -> None:
        interval = max(0.0, interval_seconds)
        lock = self._locks[source]
        async with lock:
            now = self._clock()
            wait_for = self._next_allowed.get(source, 0.0) - now
            if wait_for > 0:
                await self._sleep(wait_for)
                now = self._clock()
            delay = interval + max(0.0, self._jitter_fn())
            next_allowed = max(now, self._next_allowed.get(source, 0.0)) + delay
            self._next_allowed[source] = next_allowed
            if self._on_update is not None:
                self._on_update(source, next_allowed)
