import pytest

from app.core.rate_limit import RateLimiter
from app.storage.repository import Repository


@pytest.mark.asyncio
async def test_rate_limiter_enforces_interval_jitter_and_source_isolation():
    now = [0.0]
    slept = []

    async def fake_sleep(seconds: float) -> None:
        slept.append(seconds)
        now[0] += seconds

    limiter = RateLimiter(
        jitter_seconds=0.5,
        clock=lambda: now[0],
        sleep=fake_sleep,
        jitter_fn=lambda: 0.5,
    )
    await limiter.wait("2dehands", 10.0)
    assert slept == []

    await limiter.wait("2dehands", 10.0)
    assert slept == [pytest.approx(10.5)]

    await limiter.wait("2dehands", 10.0)
    assert len(slept) == 2
    assert slept[-1] == pytest.approx(10.5)

    # Another source has its own bucket and is not delayed by the first one.
    await limiter.wait("vroom", 10.0)
    assert len(slept) == 2

    # Zero interval never sleeps.
    before = len(slept)
    await limiter.wait("marktplaats", 0.0)
    assert len(slept) == before


@pytest.mark.asyncio
async def test_rate_limit_state_persists_and_restores(tmp_path):
    repo = Repository(str(tmp_path / "rate-limit.db"))
    try:
        now = [1000.0]
        slept = []

        async def fake_sleep(seconds: float) -> None:
            slept.append(seconds)
            now[0] += seconds

        limiter = RateLimiter(
            clock=lambda: now[0],
            sleep=fake_sleep,
            jitter_fn=lambda: 0.0,
            on_update=repo.save_rate_limit,
        )
        await limiter.wait("2dehands", 10.0)
        assert slept == []
        assert limiter.next_allowed_at("2dehands") == pytest.approx(1010.0)
        assert repo.load_rate_limits() == {"2dehands": pytest.approx(1010.0)}

        restored_now = [1000.0]
        restored_slept = []

        async def restored_sleep(seconds: float) -> None:
            restored_slept.append(seconds)
            restored_now[0] += seconds

        restored = RateLimiter(
            clock=lambda: restored_now[0],
            sleep=restored_sleep,
            jitter_fn=lambda: 0.0,
            initial_next_allowed=repo.load_rate_limits(),
        )
        await restored.wait("2dehands", 10.0)
        assert restored_slept == [pytest.approx(10.0)]
    finally:
        repo.close()
