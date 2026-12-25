"""Search for the web app: a browser cannot read the listing sites itself, so the server does it.

One page per site and per search, kept a few minutes for everybody. The adverts are never saved in
the database: a saved advert would no longer be "new" for the alerts.
"""

from __future__ import annotations

import asyncio
import logging
import re
import time
from collections import OrderedDict
from datetime import datetime, timezone
from typing import Any

from ..core.errors import FetchBlocked, FetchFailed, RobotsDisallowed, SourcePaused
from ..core.normalize import canonical_seller_type, clean_text, matches_query, strip_accents
from ..core.quality import QualityAction, check as quality_check
from ..core.rate_limit import RateLimiter
from ..core.soft_mode import SoftModeController
from ..core.vehicle_brands import brands_in, model_of
from ..models import Listing, ListingQuery
from ..sources.base import SourceAdapter
from ..sources.portals import PortalAdapter
from ..storage.repository import Repository

logger = logging.getLogger(__name__)

CACHE_SECONDS = 600
MAX_CACHED_PAGES = 80
# A visitor does not wait longer than this for one site; the others still answer.
SOURCE_TIMEOUT_SECONDS = 25.0
STORED_PER_SEARCH = 100
DEFAULT_COUNTRIES = ("BE", "NL")

LABELS = {
    "2ememain": "2ememain",
    "2dehands": "2dehands",
    "marktplaats": "Marktplaats",
    "vroom": "Vroom",
    "viabovag": "viaBOVAG",
    "autotrack": "AutoTrack",
}


def normalize_query(query: str) -> str:
    return re.sub(r"\s+", " ", strip_accents(clean_text(query).lower())).strip()


def _named(item: dict[str, Any], query: str) -> bool:
    return matches_query({**item, "model": f"{item['model']} {item['version']}"}, query)


def _coordinates(extra: dict[str, Any]) -> tuple[float | None, float | None]:
    raw = extra.get("raw")
    location = raw.get("location") if isinstance(raw, dict) else None
    if not isinstance(location, dict):
        return None, None
    lat, lon = location.get("latitude"), location.get("longitude")
    if not isinstance(lat, (int, float)) or not isinstance(lon, (int, float)) or not (lat or lon):
        return None, None
    return round(float(lat), 3), round(float(lon), 3)


def web_listing(item: dict[str, Any], label: str = "") -> dict[str, Any]:
    """What the web app shows of one advert. No name or phone number of the seller."""
    text = f"{clean_text(item.get('brand'))} {clean_text(item.get('title'))}"
    brand_key = next(iter(brands_in(text)), "")
    model = normalize_query(clean_text(item.get("model"))) or model_of(brand_key, clean_text(item.get("title")))
    lat, lon = _coordinates(item.get("extra") or {})
    price = item.get("price")
    return {
        "id": f"{item['source']}:{item['source_listing_id']}",
        "source": item["source"],
        "sourceLabel": label or LABELS.get(item["source"], item["source"]),
        "url": clean_text(item.get("url")),
        "title": clean_text(item.get("title"))[:160],
        "brand": clean_text(item.get("brand")),
        "model": clean_text(item.get("model")),
        "version": clean_text(item.get("version")),
        # Adverts with the same two keys are about the same car model.
        "brandKey": brand_key,
        "modelKey": model,
        "year": int(item.get("year") or 0),
        "mileageKm": int(item.get("mileage_km") or 0),
        "price": float(price) if price is not None else None,
        "fuel": clean_text(item.get("fuel")),
        "gearbox": clean_text(item.get("gearbox")),
        "powerHp": int(item.get("power_hp") or 0),
        "country": clean_text(item.get("country")),
        "location": clean_text(item.get("location")),
        "lat": lat,
        "lon": lon,
        "sellerType": canonical_seller_type(item.get("seller_type")),
        "imageUrl": clean_text(item.get("image_url")),
        "description": clean_text(item.get("description"))[:400],
    }


class WebSearchService:
    def __init__(
        self,
        adapters: dict[str, SourceAdapter],
        repository: Repository,
        fetcher: Any,
        soft_mode: SoftModeController,
        *,
        portals: dict[str, PortalAdapter] | None = None,
        rate_limiter: RateLimiter | None = None,
        clock=time.time,
        timeout_seconds: float = SOURCE_TIMEOUT_SECONDS,
    ):
        self._adapters = {
            name: adapter for name, adapter in adapters.items() if name in LABELS and name != "2dehands"
        }
        self._labels = {name: LABELS[name] for name in self._adapters}
        for name, portal in (portals or {}).items():
            self._adapters[name] = portal
            self._labels[name] = portal.label
        self._stored = set(self._labels) & set(LABELS)
        # One page at a time in memory, next to the event loop: the alerts keep running meanwhile.
        self._reading = asyncio.Lock()
        self._repository = repository
        self._fetcher = fetcher
        self._soft_mode = soft_mode
        self._rate_limiter = rate_limiter
        self._clock = clock
        self._timeout = timeout_seconds
        self._cache: OrderedDict[tuple[str, str], tuple[float, list[dict[str, Any]]]] = OrderedDict()
        self._running: dict[tuple[str, str], asyncio.Task[tuple[str, list[dict[str, Any]]]]] = {}
        # Searches of the day per account: {uid: {search, ...}}.
        self._day = ""
        self._searches: dict[str, set[str]] = {}

    # ------------------------------------------------------------ daily limit
    def searches_left(self, uid: str, query: str, limit: int) -> int | None:
        """Count this search once per day. Searches left after it, or None when the limit is reached."""
        today = datetime.fromtimestamp(self._clock(), timezone.utc).strftime("%Y-%m-%d")
        if today != self._day:
            self._day, self._searches = today, {}
        done = self._searches.setdefault(uid, set())
        key = normalize_query(query)
        if key not in done:
            if len(done) >= limit:
                return None
            done.add(key)
        return limit - len(done)

    # ----------------------------------------------------------------- search
    async def search(self, query: str, country: str = "", market: str = "") -> dict[str, Any]:
        """Adverts of every site for this text. Without text: the newest ones already known.

        `peers` holds adverts of the resale country (`market`) when the search itself does not cover it:
        the usual price there is what a margin is worked out from.
        """
        wanted = {country} if country else set(DEFAULT_COUNTRIES)
        if not market or market in wanted or not normalize_query(query):
            return {**await self._search(query, wanted), "peers": []}
        found, peers = await asyncio.gather(self._search(query, wanted), self._search(query, {market}))
        return {**found, "peers": peers["items"]}

    async def _search(self, query: str, countries: set[str]) -> dict[str, Any]:
        cleaned = normalize_query(query)
        adapters = [
            adapter for adapter in self._adapters.values() if any(adapter.supports(country) for country in countries)
        ]
        live = [(adapter, adapter.build_query_url(cleaned)) for adapter in adapters] if cleaned else []
        live = [(adapter, url) for adapter, url in live if url]
        answers = await asyncio.gather(*(self._site(adapter, url) for adapter, url in live))
        items: dict[str, dict[str, Any]] = {}
        reports: dict[str, dict[str, Any]] = {
            adapter.name: {"source": adapter.name, "label": self._labels[adapter.name], "status": "ok", "count": 0}
            for adapter in adapters
        }
        for (adapter, _), (status, found) in zip(live, answers):
            reports[adapter.name]["status"] = status
            for item in found:
                if not adapter.searches_text and not _named(item, cleaned):
                    continue
                items.setdefault(item["id"], item)
        known = [adapter.name for adapter in adapters if adapter.name in self._stored]
        if known:
            stored, _ = self._repository.list_listings(
                ListingQuery(
                    query=cleaned, sources=known, page_size=STORED_PER_SEARCH
                )
            )
            for row in stored:
                item = web_listing(row)
                items.setdefault(item["id"], item)
        for item in items.values():
            reports[item["source"]]["count"] += 1
        return {"items": list(items.values()), "sources": list(reports.values())}

    async def _site(self, adapter: SourceAdapter, url: str) -> tuple[str, list[dict[str, Any]]]:
        key = (adapter.name, url)
        cached = self._cache.get(key)
        if cached is not None and cached[0] > self._clock():
            return "ok", cached[1]
        if self._rate_limiter is not None and (
            self._rate_limiter.next_allowed_at(adapter.name) - self._clock() > self._timeout
        ):
            return "busy", []
        task = self._running.get(key)
        if task is None:
            # Two people with the same search share one request.
            task = asyncio.create_task(self._read(adapter, url), name=f"web-search-{adapter.name}")
            self._running[key] = task
            task.add_done_callback(lambda _: self._running.pop(key, None))
        try:
            # Shielded: the page is still kept for the next visitor when this one stops waiting.
            return await asyncio.wait_for(asyncio.shield(task), self._timeout)
        except asyncio.TimeoutError:
            return "busy", []

    async def _read(self, adapter: SourceAdapter, url: str) -> tuple[str, list[dict[str, Any]]]:
        country = adapter.default_country
        try:
            html = await self._fetcher.fetch(
                url,
                source=adapter.name,
                country=country,
                min_interval_seconds=adapter.min_interval_seconds,
                interval_multiplier=self._soft_mode.interval_multiplier(adapter.name),
            )
            self._soft_mode.record_success(adapter.name)
            async with self._reading:
                page = await asyncio.to_thread(adapter.parse_search_page, html, url, country)
            del html
            if not page.listings:
                logger.info("web_search_empty", extra={"event": "web_search_empty", "source": adapter.name})
            found = [web_listing(item, self._labels[adapter.name]) for item in self._kept(page.listings)]
        except (SourcePaused, RobotsDisallowed) as exc:
            logger.info(
                "web_search_skipped",
                extra={"event": "web_search_skipped", "source": adapter.name, "error": str(exc)[:200]},
            )
            return "unavailable", []
        except FetchBlocked as exc:
            self._soft_mode.record_failure(adapter.name, str(exc))
            return "unavailable", []
        except FetchFailed as exc:
            if getattr(exc, "reason", "") == "HTTP 404":
                found = []  # The site has no page for this brand.
            else:
                self._soft_mode.record_failure(adapter.name, str(exc))
                return "unavailable", []
        except Exception:
            logger.exception("web_search_failed", extra={"event": "web_search_failed", "source": adapter.name})
            return "unavailable", []
        self._cache[(adapter.name, url)] = (self._clock() + CACHE_SECONDS, found)
        self._cache.move_to_end((adapter.name, url))
        while len(self._cache) > MAX_CACHED_PAGES:
            self._cache.popitem(last=False)
        return "ok", found

    @staticmethod
    def _kept(listings: list[Listing]) -> list[dict[str, Any]]:
        kept = []
        for listing in listings:
            verdict = quality_check(listing)
            if verdict.action != QualityAction.REJECT:
                kept.append({**listing.model_dump(), **verdict.fixes})
        return kept

    async def aclose(self) -> None:
        running = list(self._running.values())
        for task in running:
            task.cancel()
        await asyncio.gather(*running, return_exceptions=True)
