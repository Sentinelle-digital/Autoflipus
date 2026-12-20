import pytest

from app.core.errors import SourcePaused
from app.core.soft_mode import SoftModeController


def test_soft_mode_slows_then_pauses_and_recovers_after_cooldown():
    now = [1000.0]
    controller = SoftModeController(
        slow_after_failures=2,
        pause_after_failures=3,
        cooldown_seconds=60,
        slow_multiplier=2.0,
        slow_duration_seconds=30,
        clock=lambda: now[0],
    )
    assert controller.interval_multiplier("2dehands") == 1.0

    assert controller.record_failure("2dehands", "HTTP 403") == "normal"
    controller.check("2dehands")
    assert controller.interval_multiplier("2dehands") == 1.0

    assert controller.record_failure("2dehands", "HTTP 403") == "slowed"
    assert controller.interval_multiplier("2dehands") == 2.0
    assert controller.snapshot("2dehands")["paused"] is False

    now[0] += 31
    assert controller.interval_multiplier("2dehands") == 1.0
    controller.record_success("2dehands")

    assert controller.record_failure("2dehands", "HTTP 403") == "normal"
    assert controller.record_failure("2dehands", "HTTP 403") == "slowed"
    assert controller.record_failure("2dehands", "HTTP 403") == "paused"

    with pytest.raises(SourcePaused) as exc:
        controller.check("2dehands")
    assert exc.value.retry_after_seconds == pytest.approx(60.0)
    snapshot = controller.snapshot("2dehands")
    assert snapshot["paused"] is True
    assert snapshot["consecutive_failures"] == 3
    assert snapshot["interval_multiplier"] == 1.0

    now[0] += 61
    controller.check("2dehands")
    assert controller.snapshot("2dehands")["paused"] is False
    controller.record_success("2dehands")
    assert controller.snapshot("2dehands")["consecutive_failures"] == 0


def test_soft_mode_snapshot_restore_and_slow_expiry():
    now = [500.0]
    first = SoftModeController(
        slow_after_failures=1,
        pause_after_failures=2,
        cooldown_seconds=120,
        slow_multiplier=3.0,
        slow_duration_seconds=40,
        clock=lambda: now[0],
    )
    assert first.record_failure("vroom", "HTTP 403") == "slowed"
    snapshot = first.snapshot("vroom")
    assert snapshot["slow_until"] == 540.0
    assert snapshot["interval_multiplier"] == 3.0
    assert snapshot["last_error"] == "HTTP 403"

    now[0] = 541.0
    assert first.interval_multiplier("vroom") == 1.0

    restored = SoftModeController(clock=lambda: 500.0)
    restored.restore("vroom", snapshot)
    restored_snapshot = restored.snapshot("vroom")
    assert restored_snapshot["interval_multiplier"] == 3.0
    assert restored_snapshot["last_error"] == "HTTP 403"
    assert restored.interval_multiplier("vroom") == 3.0
