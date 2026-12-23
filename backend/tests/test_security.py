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
