import pytest

from app.config import Settings
from app.core.errors import FetchBlocked, RobotsDisallowed, SourcePaused
from app.core.http import HttpFetcher, is_challenge_page, normalize_proxy_url
from app.core.rate_limit import RateLimiter
from app.core.robots import RobotsService
from tests.helpers import make_settings, make_soft


class FakeResponse:
    def __init__(self, status_code: int, text: str = "", headers: dict | None = None):
        self.status_code = status_code
        self.text = text
        self.headers = headers or {}


class FakeClient:
    def __init__(self, responses):
        self.responses = list(responses)
        self.calls = []

    async def get(self, url, **kwargs):
        self.calls.append((url, kwargs))
        response = self.responses.pop(0)
        if isinstance(response, BaseException):
            raise response
        return response

    async def aclose(self):
        return None


def test_normalize_proxy_url_accepts_http_proxies_and_rejects_other_schemes():
    assert normalize_proxy_url("") == ""
    assert normalize_proxy_url("  http://user:pass@proxy.example:8080  ") == "http://user:pass@proxy.example:8080"
    assert normalize_proxy_url("proxy.example:3128") == "http://proxy.example:3128"
    with pytest.raises(ValueError):
        normalize_proxy_url("socks5://proxy.example:1080")
    with pytest.raises(ValueError):
        normalize_proxy_url("ftp://proxy.example")
    with pytest.raises(ValueError):
        normalize_proxy_url("http://")


def test_proxy_url_is_normalised_and_validated_in_settings(monkeypatch):
    for key in ("AUTOFLIP_PROXY_URL", "AUTOFLIP_API_KEY", "AUTOFLIP_DEV_MODE", "DEV_MODE", "ENVIRONMENT", "AUTOFLIP_ENVIRONMENT"):
        monkeypatch.delenv(key, raising=False)
    settings = Settings(_env_file=None, proxy_url="proxy.example:3128")
    assert settings.proxy_url == "http://proxy.example:3128"
    assert settings.proxy_configured is True
    with pytest.raises(ValueError):
        Settings(_env_file=None, proxy_url="socks5://proxy.example:1080")
    with pytest.raises(ValueError):
        Settings(_env_file=None, proxy_url="ftp://proxy.example")
    with pytest.raises(ValueError):
        Settings(_env_file=None, log_level="LOUD")
    with pytest.raises(ValueError):
        Settings(_env_file=None, scheduler_source_intervals="vroom")
    with pytest.raises(ValueError):
        Settings(_env_file=None, firestore_collection="bad/name")
    firestore_settings = Settings(
        _env_file=None,
        firestore_sync_enabled=True,
        firebase_project_id=" demo-project ",
        firebase_credentials_json=" {\"type\": \"service_account\"} ",
    )
    assert firestore_settings.firebase_project_id == "demo-project"
    assert firestore_settings.firebase_credentials_json_value == '{"type": "service_account"}'
    assert "service_account" not in repr(firestore_settings)


def test_http_fetcher_passes_configured_proxy_to_client(monkeypatch):
    captured = {}

    class DummyAsyncClient:
        def __init__(self, **kwargs):
            captured.update(kwargs)

        async def aclose(self):
            return None

    monkeypatch.setattr("app.core.http.httpx.AsyncClient", DummyAsyncClient)
    settings = make_settings(":memory:", proxy_url="http://user:pass@proxy.example:8080")
    HttpFetcher(settings, soft_mode=make_soft(settings), rate_limiter=RateLimiter())
    assert captured["proxy"] == "http://user:pass@proxy.example:8080"
    assert captured["timeout"] == settings.http_timeout_seconds


def test_challenge_page_detection():
    assert is_challenge_page("<html><head><title>Just a moment...</title></head><body>...</body></html>")
    assert is_challenge_page("<html><head><title>Zugriff verweigert / Access denied</title></head></html>")
    assert is_challenge_page("<html><body><div class='cf-chl-widget'></div></body></html>")
    assert not is_challenge_page("<html><head><title>Audi Q2 occasion</title></head><body>Annonce normale</body></html>")


@pytest.mark.asyncio
async def test_robots_disallowed_never_touches_network():
    settings = make_settings(":memory:", robots_enforce=True, rotate_user_agents=False)
    soft = make_soft(settings)
    client = FakeClient([])
    fetcher = HttpFetcher(settings, soft_mode=soft, rate_limiter=RateLimiter(), client=client)

    async def fetch_robots(url: str) -> tuple[int, str]:
        return 200, "User-agent: *\nDisallow: /fr/lst?\n"

    robots = RobotsService(fetch_robots, "AutoFlipBot/1.0", enabled=True, clock=lambda: 0.0)
    fetcher.set_robots(robots)

    with pytest.raises(RobotsDisallowed):
        await fetcher.fetch("https://www.autoscout24.be/fr/lst?atype=C", source="autoscout24", country="BE")
    assert client.calls == []


@pytest.mark.asyncio
async def test_soft_pause_blocks_before_any_http_request():
    settings = make_settings(":memory:", soft_slow_after_failures=1, soft_pause_after_failures=1)
    soft = make_soft(settings)
    soft.record_failure("2dehands", "HTTP 403")
    client = FakeClient([])
    fetcher = HttpFetcher(settings, soft_mode=soft, rate_limiter=RateLimiter(), client=client)

    with pytest.raises(SourcePaused):
        await fetcher.fetch("https://www.2dehands.be/l/auto-s/", source="2dehands")
    assert client.calls == []


@pytest.mark.asyncio
async def test_http_403_is_blocked_immediately_and_429_retries():
    settings = make_settings(":memory:", http_max_retries=2, retry_base_delay_seconds=0.0)
    slept = []

    async def fake_sleep(seconds: float) -> None:
        slept.append(seconds)

    soft = make_soft(settings)
    client = FakeClient([FakeResponse(403, "Access denied")])
    fetcher = HttpFetcher(
        settings,
        soft_mode=soft,
        rate_limiter=RateLimiter(sleep=fake_sleep),
        client=client,
        sleep=fake_sleep,
    )
    with pytest.raises(FetchBlocked):
        await fetcher.fetch("https://suchen.mobile.de/fahrzeuge/search.html", source="mobilede", min_interval_seconds=0)
    assert len(client.calls) == 1
    assert slept == []
    assert soft.snapshot("mobilede")["consecutive_failures"] == 0

    client_429 = FakeClient([FakeResponse(429, "slow down", {"Retry-After": "2"}), FakeResponse(200, "<html>ok</html>")])
    fetcher_429 = HttpFetcher(
        settings,
        soft_mode=make_soft(settings),
        rate_limiter=RateLimiter(sleep=fake_sleep),
        client=client_429,
        sleep=fake_sleep,
    )
    html = await fetcher_429.fetch("https://www.2dehands.be/l/auto-s/", source="2dehands", min_interval_seconds=0)
    assert html == "<html>ok</html>"
    assert len(client_429.calls) == 2
    assert slept == [2.0]

    challenge_client = FakeClient([FakeResponse(200, "<html><head><title>Just a moment...</title></head></html>")])
    fetcher_challenge = HttpFetcher(
        settings,
        soft_mode=make_soft(settings),
        rate_limiter=RateLimiter(),
        client=challenge_client,
    )
    with pytest.raises(FetchBlocked) as exc:
        await fetcher_challenge.fetch("https://www.vroom.be/fr/offres/voitures-occasion", source="vroom")
    assert "challenge" in str(exc.value)
