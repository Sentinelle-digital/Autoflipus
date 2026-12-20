from __future__ import annotations

import time
from typing import Any, Callable

from ..models import SourceSoftState
from .errors import SourcePaused


class SoftModeController:
    """Per-source circuit breaker: slow down on errors, then pause for a cooldown."""

    def __init__(
        self,
        *,
        slow_after_failures: int = 2,
        pause_after_failures: int = 3,
        cooldown_seconds: int = 900,
        slow_multiplier: float = 2.0,
        slow_duration_seconds: int = 1800,
        clock: Callable[[], float] = time.time,
    ):
        self._slow_after = max(1, slow_after_failures)
        self._pause_after = max(self._slow_after, pause_after_failures)
        self._cooldown = cooldown_seconds
        self._slow_multiplier = max(1.0, slow_multiplier)
        self._slow_duration = slow_duration_seconds
        self._clock = clock
        self._states: dict[str, SourceSoftState] = {}

    def _state(self, source: str) -> SourceSoftState:
        state = self._states.get(source)
        if state is None:
            state = SourceSoftState()
            self._states[source] = state
        return state

    def check(self, source: str) -> None:
        state = self._state(source)
        now = self._clock()
        if now < state.paused_until:
            raise SourcePaused(source, state.paused_until - now)
        if state.slow_until and now >= state.slow_until:
            state.slow_until = 0.0
            state.interval_multiplier = 1.0

    def interval_multiplier(self, source: str) -> float:
        state = self._state(source)
        now = self._clock()
        if state.slow_until and now >= state.slow_until:
            state.slow_until = 0.0
            state.interval_multiplier = 1.0
        return state.interval_multiplier

    def record_success(self, source: str) -> None:
        state = self._state(source)
        state.consecutive_failures = 0
        state.last_success_at = self._clock()
        if state.paused_until and self._clock() >= state.paused_until:
            state.paused_until = 0.0

    def record_failure(self, source: str, reason: str) -> str:
        """Register a failure. Returns 'paused', 'slowed' or 'normal'."""
        state = self._state(source)
        now = self._clock()
        state.consecutive_failures += 1
        state.last_error = reason[:500]
        state.last_failure_at = now

        if state.consecutive_failures >= self._pause_after:
            state.paused_until = now + self._cooldown
            state.slow_until = 0.0
            state.interval_multiplier = 1.0
            return "paused"

        if state.consecutive_failures >= self._slow_after:
            state.slow_until = now + self._slow_duration
            state.interval_multiplier = self._slow_multiplier
            return "slowed"

        return "normal"

    def snapshot(self, source: str) -> dict[str, Any]:
        state = self._state(source)
        now = self._clock()
        paused_retry = max(0.0, state.paused_until - now)
        return {
            "source": source,
            "consecutive_failures": state.consecutive_failures,
            "paused": paused_retry > 0,
            "paused_until": state.paused_until,
            "slow_until": state.slow_until,
            "retry_after_seconds": round(paused_retry, 1),
            "interval_multiplier": state.interval_multiplier,
            "last_error": state.last_error,
            "last_success_at": state.last_success_at,
            "last_failure_at": state.last_failure_at,
        }

    def snapshot_all(self, sources: list[str]) -> list[dict[str, Any]]:
        return [self.snapshot(source) for source in sources]

    def restore(self, source: str, data: dict[str, Any]) -> None:
        state = self._state(source)
        state.consecutive_failures = int(data.get("consecutive_failures") or 0)
        state.paused_until = float(data.get("paused_until") or 0.0)
        state.slow_until = float(data.get("slow_until") or 0.0)
        state.interval_multiplier = float(data.get("interval_multiplier") or 1.0)
        state.last_error = str(data.get("last_error") or "")
        state.last_success_at = data.get("last_success_at")
        state.last_failure_at = data.get("last_failure_at")
