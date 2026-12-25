from __future__ import annotations

import asyncio
import random
import logging
import re
from typing import Any

import httpx

from ..config import Settings
from .errors import FetchBlocked, FetchFailed, RobotsDisallowed
from .proxy import normalize_proxy_url
from .rate_limit import RateLimiter
from .robots import RobotsService
from .soft_mode import SoftModeController

_BROWSER_UAS = (
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36",
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36",
    "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Safari/605.1.15",
    "Mozilla/5.0 (X11; Ubuntu; Linux x86_64; rv:133.0) Gecko/20100101 Firefox/133.0",
)

_ACCEPT_LANGUAGE = {
    "BE": "fr-BE,fr;q=0.9,nl-BE;q=0.8,en;q=0.7",
    "FR": "fr-FR,fr;q=0.9,en;q=0.7",
    "DE": "de-DE,de;q=0.9,en;q=0.7",
    "NL": "nl-NL,nl;q=0.9,en;q=0.7",
    "ES": "es-ES,es;q=0.9,en;q=0.7",
    "LU": "fr-LU,fr;q=0.9,de;q=0.8,en;q=0.7",
    "IT": "it-IT,it;q=0.9,en;q=0.7",
    "AT": "de-AT,de;q=0.9,en;q=0.7",
    "PT": "pt-PT,pt;q=0.9,en;q=0.7",
}

logger = logging.getLogger(__name__)

_TITLE_RE = re.compile(r"<title[^>]*>(.*?)</title>", re.S | re.I)
_CHALLENGE_TITLE_MARKERS = (
    "just a moment",
    "access denied",
    "zugriff verweigert",
    "attention required",
    "request blocked",
    "captcha",
)
_CHALLENGE_BODY_MARKERS = (
    "cf-chl-",
    "challenge-platform",
    "captcha-delivery",
    "enable javascript and cookies to continue",
)


def is_challenge_page(html: str) -> bool:
    head = html[:20_000]
    title_match = _TITLE_RE.search(head)
    if title_match:
        title = title_match.group(1).lower()
        if any(marker in title for marker in _CHALLENGE_TITLE_MARKERS):
            return True
    if len(html) < 20_000:
        low = html.lower()
        if any(marker in low for marker in _CHALLENGE_BODY_MARKERS):
            return True
    return False


def _parse_retry_after(value: str | None) -> float | None:
    if not value:
        return None
    try:
        return max(0.0, min(float(value.strip()), 120.0))
    except ValueError:
        return None


class HttpFetcher:
    """Polite HTTP client: robots.txt, per-source rate limit, retries and soft-mode check."""

    def __init__(
        self,
        settings: Settings,
        *,
        soft_mode: SoftModeController,
        rate_limiter: RateLimiter,
        client: httpx.AsyncClient | None = None,
        sleep=asyncio.sleep,
        rng: random.Random | None = None,
    ):
        self._settings = settings
        self._soft_mode = soft_mode
        self._rate_limiter = rate_limiter
        self._sleep = sleep
        self._rng = rng or random.Random()
        self._robots: RobotsService | None = None
        self._client = client or httpx.AsyncClient(
            timeout=settings.http_timeout_seconds,
            follow_redirects=True,
            proxy=normalize_proxy_url(settings.proxy_url) or None,
        )

    def set_robots(self, robots: RobotsService) -> None:
        self._robots = robots

    def _headers(self, country: str = "") -> dict[str, str]:
        if self._settings.rotate_user_agents:
            user_agent = self._rng.choice(_BROWSER_UAS)
        else:
            user_agent = self._settings.user_agent
        return {
            "User-Agent": user_agent,
            "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Language": _ACCEPT_LANGUAGE.get(country.upper(), "en;q=0.9"),
            "Cache-Control": "no-cache",
        }

    def _retry_delay(self, attempt: int, retry_after: str | None) -> float:
        parsed = _parse_retry_after(retry_after)
        if parsed is not None:
            return parsed
        base = max(0.0, self._settings.retry_base_delay_seconds)
        return min(60.0, base * (2 ** attempt))

    async def fetch_robots_text(self, url: str) -> tuple[int, str]:
        try:
            response = await self._client.get(
                url,
                headers={
                    "User-Agent": self._settings.user_agent,
                    "Accept": "text/plain,*/*;q=0.8",
                },
            )
            return response.status_code, response.text
        except httpx.HTTPError:
            return 0, ""

    async def fetch(
        self,
        url: str,
        *,
        source: str,
        country: str = "",
        min_interval_seconds: float = 0.0,
        interval_multiplier: float = 1.0,
        respect_robots: bool = True,
    ) -> str:
        self._soft_mode.check(source)
        if respect_robots and self._robots is not None:
            if not await self._robots.is_allowed(url):
                raise RobotsDisallowed(url, self._settings.user_agent)

        interval = (
            max(0.0, min_interval_seconds)
            * max(0.05, self._settings.rate_limit_multiplier)
            * max(0.1, interval_multiplier)
        )
        attempts = max(0, self._settings.http_max_retries) + 1
        last_reason = "unknown error"

        for attempt in range(attempts):
            await self._rate_limiter.wait(source, interval)
            try:
                response = await self._client.get(url, headers=self._headers(country))
            except httpx.HTTPError as exc:
                last_reason = f"{type(exc).__name__}: {exc}"
                logger.debug(
                    "http_request_error",
                    extra={
                        "event": "http_request_error",
                        "source": source,
                        "attempt": attempt + 1,
                        "error_type": type(exc).__name__,
                    },
                )
                if attempt + 1 < attempts:
                    await self._sleep(self._retry_delay(attempt, None))
                    continue
                raise FetchFailed(source, url, last_reason) from exc

            status = response.status_code
            if 200 <= status < 300:
                if is_challenge_page(response.text):
                    raise FetchBlocked(source, url, status, "anti-bot challenge page")
                return response.text
            if status in (401, 403, 451):
                raise FetchBlocked(source, url, status, "access denied by source")
            if status in (429, 503):
                last_reason = f"HTTP {status}"
                if attempt + 1 < attempts:
                    await self._sleep(self._retry_delay(attempt, response.headers.get("Retry-After")))
                    continue
                raise FetchBlocked(source, url, status, "rate limited by source")
            if 500 <= status < 600:
                last_reason = f"HTTP {status}"
                if attempt + 1 < attempts:
                    await self._sleep(self._retry_delay(attempt, response.headers.get("Retry-After")))
                    continue
                raise FetchFailed(source, url, last_reason)
            raise FetchFailed(source, url, f"HTTP {status}")

        raise FetchFailed(source, url, last_reason)

    async def aclose(self) -> None:
        await self._client.aclose()
