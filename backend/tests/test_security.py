from __future__ import annotations

import asyncio

import pytest
from fastapi.testclient import TestClient
from pydantic import ValidationError

from app.config import Settings
from app.core.client_rate_limit import ClientRateLimiter
from app.core.net_guard import assert_public_url, is_public_host_literal
from app.main import create_app
from app.models import AlertRuleCreate

from .helpers import make_settings


def test_scrape_route_needs_admin_token_not_just_public_api_key(tmp_path):
    settings = make_settings(tmp_path / "admin.db")
    with TestClient(create_app(settings)) as client:
        only_key = client.post("/v1/scrape", json={"sources": ["2dehands"]}, headers={"X-API-Key": "test-secret"})
        assert only_key.status_code == 403
        wrong = client.post(
            "/v1/scrape",
            json={"sources": ["2dehands"]},
            headers={"X-API-Key": "test-secret", "X-Admin-Token": "nope"},
        )
        assert wrong.status_code == 403


def test_scrape_route_disabled_when_no_admin_token_configured(tmp_path):
    settings = make_settings(tmp_path / "noadmin.db", admin_token="")
    with TestClient(create_app(settings)) as client:
        response = client.post(
            "/v1/scrape",
            json={"sources": ["2dehands"]},
            headers={"X-API-Key": "test-secret", "X-Admin-Token": ""},
        )
        assert response.status_code == 403


def test_secure_defaults():
    settings = Settings(_env_file=None)
    assert settings.plan_enforcement_enabled is True
    assert settings.cors_origins == ""
    assert settings.api_rate_limit_per_minute > 0


def test_docs_hidden_in_production(tmp_path):
    with TestClient(create_app(make_settings(tmp_path / "docs.db"))) as client:
        assert client.get("/docs").status_code == 404
        assert client.get("/openapi.json").status_code == 404
        assert client.get("/health").headers["X-Content-Type-Options"] == "nosniff"


def test_api_rate_limit_returns_429(tmp_path):
    settings = make_settings(tmp_path / "rl.db", api_rate_limit_per_minute=3)
    with TestClient(create_app(settings)) as client:
        codes = [client.get("/v1/sources", headers={"X-API-Key": "test-secret"}).status_code for _ in range(5)]
    assert codes[:3] == [200, 200, 200]
    assert codes[3:] == [429, 429]


def test_rate_limiter_window_slides():
    now = [0.0]
    limiter = ClientRateLimiter(2, clock=lambda: now[0])
    assert limiter.allow("a") and limiter.allow("a")
    assert not limiter.allow("a")
    assert limiter.allow("b")
    now[0] = 61.0
    assert limiter.allow("a")


@pytest.mark.parametrize(
    "url",
    [
        "http://hooks.example/alert",
        "https://127.0.0.1/x",
        "https://169.254.169.254/latest/meta-data",
        "https://10.0.0.5/hook",
        "https://192.168.1.1/hook",
        "https://localhost/hook",
        "https://[::1]/hook",
        "https://metadata.google.internal/",
    ],
)
def test_webhook_rejects_internal_or_plain_http(url):
    with pytest.raises(ValidationError):
        AlertRuleCreate(name="x", query="golf", webhook_url=url)


def test_webhook_accepts_public_https():
    rule = AlertRuleCreate(name="x", query="golf", webhook_url="https://hooks.example/alert")
    assert rule.webhook_url == "https://hooks.example/alert"


def test_host_literal_guard():
    assert is_public_host_literal("hooks.example")
    assert is_public_host_literal("8.8.8.8")
    assert not is_public_host_literal("::ffff:127.0.0.1")
    assert not is_public_host_literal("printer.local")


def test_send_time_dns_check_blocks_internal_resolution(monkeypatch):
    async def fake_getaddrinfo(host, port, **kwargs):
        return [(None, None, None, "", ("10.1.2.3", port))]

    async def run():
        loop = asyncio.get_running_loop()
        monkeypatch.setattr(loop, "getaddrinfo", fake_getaddrinfo)
        with pytest.raises(ValueError):
            await assert_public_url("https://rebind.example/hook")

    asyncio.run(run())


def test_rate_limit_is_per_visitor_behind_fly(tmp_path):
    settings = make_settings(tmp_path / "fly.db", api_rate_limit_per_minute=1, client_ip_header="Fly-Client-IP")
    with TestClient(create_app(settings)) as client:

        def call(client_ip: str, forwarded: str) -> int:
            # Fly ends X-Forwarded-For with the address of the app, the same for every visitor.
            headers = {
                "X-API-Key": "test-secret",
                "Fly-Client-IP": client_ip,
                "X-Forwarded-For": f"{forwarded}, 66.241.0.1",
            }
            return client.get("/v1/sources", headers=headers).status_code

        assert call("198.51.100.1", "198.51.100.1") == 200
        assert call("198.51.100.2", "198.51.100.2") == 200
        # A made-up X-Forwarded-For does not give a fresh allowance.
        assert call("198.51.100.1", "203.0.113.9") == 429


def test_last_forwarded_hop_is_used_behind_other_proxies(tmp_path):
    settings = make_settings(tmp_path / "proxy.db", api_rate_limit_per_minute=1, trust_forwarded_for=True)
    with TestClient(create_app(settings)) as client:

        def call(forwarded: str) -> int:
            headers = {"X-API-Key": "test-secret", "X-Forwarded-For": forwarded}
            return client.get("/v1/sources", headers=headers).status_code

        assert [call("198.51.100.1"), call("198.51.100.2"), call("203.0.113.9, 198.51.100.1")] == [200, 200, 429]
