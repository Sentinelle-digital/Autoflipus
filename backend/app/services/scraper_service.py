from __future__ import annotations

import logging
import time
from dataclasses import dataclass, field
from typing import Any

from ..config import Settings
from ..core.errors import FetchBlocked, FetchFailed, RobotsDisallowed, SourcePaused
from ..core.normalize import clean_text, matches_query
from ..core.quality import QualityAction, check as quality_check, reason_key
from ..core.soft_mode import SoftModeController
from ..core.vehicle_brands import alert_brands
from ..models import Listing, ScrapeRunSummary, utcnow
from ..sources.base import SourceAdapter
from ..sources.registry import resolve_adapter, resolve_source_name
from ..storage.repository import Repository
from .newest_scan import FrontNotFound, FrontState, NewestScanner

logger = logging.getLogger(__name__)


@dataclass
class _SaveCounts:
    created: int = 0
    updated: int = 0
    duplicates: int = 0
    price_changes: int = 0
    rejected: int = 0
    rejected_reasons: dict[str, int] = field(default_factory=dict)
    saved: list[dict[str, Any]] = field(default_factory=list)


class ScrapeService:
    """Orchestrates adapters, fetcher, soft mode and persistence."""

    def __init__(
        self,
        settings: Settings,
        adapters: dict[str, SourceAdapter],
        repository: Repository,
        fetcher: Any,
        soft_mode: SoftModeController,
        *,
        alerts: Any = None,
        firestore_sync: Any = None,
    ):
        self._settings = settings
        self._adapters = adapters
        self._repository = repository
        self._fetcher = fetcher
        self._soft_mode = soft_mode
        self._alerts = alerts
        self._firestore_sync = firestore_sync
        # Where the newest adverts start, per source and brand page (see newest_scan).
        self._fronts: dict[tuple[str, str], FrontState] = {}
        self._missing_brand_pages: set[tuple[str, str]] = set()

    @property
    def adapters(self) -> dict[str, SourceAdapter]:
        return self._adapters

    def sources_info(self) -> list[dict[str, Any]]:
        metrics = self._repository.scrape_metrics_by_source()
        result: list[dict[str, Any]] = []
        for adapter in self._adapters.values():
            source_metrics = metrics.get(adapter.name, {})
            result.append(
                {
                    "name": adapter.name,
                    "countries": list(adapter.countries),
                    "default_country": adapter.default_country,
                    "min_interval_seconds": adapter.min_interval_seconds,
                    "site_url": adapter.site_url,
                    "category": adapter.category,
                    "availability": adapter.availability,
                    "access_note": adapter.access_note,
                    "proxy_configured": self._settings.proxy_configured,
                    "last_run_status": source_metrics.get("status"),
                    "last_run_finished_at": source_metrics.get("finished_at"),
                    "last_successful_scrape": source_metrics.get("last_success_at"),
                    "health": self._soft_mode.snapshot(adapter.name),
                }
            )
        return result

    def source_health(self) -> list[dict[str, Any]]:
        metrics = self._repository.scrape_metrics_by_source()
        result: list[dict[str, Any]] = []
        for source in self._adapters:
            snapshot = self._soft_mode.snapshot(source)
            source_metrics = metrics.get(source, {})
            snapshot["last_run_status"] = source_metrics.get("status")
            snapshot["last_successful_scrape"] = source_metrics.get("last_success_at")
            result.append(snapshot)
        return result

    async def scrape_source(
        self,
        source: str,
        country: str | None = None,
        query: str = "",
        max_pages: int | None = None,
        *,
        notify: bool = True,
    ) -> ScrapeRunSummary:
        adapter = resolve_adapter(self._adapters, source)
        code = (country or adapter.default_country).strip().upper()
        started = utcnow()
        perf_started = time.perf_counter()
        if not adapter.supports(code):
            return ScrapeRunSummary(
                run_id=None,
                source=adapter.name,
                country=code,
                status="unsupported_country",
                error=f"source '{adapter.name}' supports: {', '.join(adapter.countries)}",
                started_at=started,
                finished_at=utcnow(),
            )

        pages_limit = max(1, min(int(max_pages or 1), max(1, self._settings.max_pages_per_run)))
        cleaned_query = clean_text(query)
        run_id = self._repository.create_scrape_run(adapter.name, code, cleaned_query, started)

        pages_fetched = 0
        listings_seen = 0
        counts = _SaveCounts()
        seen_ids: set[str] = set()
        reached_last_page = False
        deactivated = 0
        status = "ok"
        error: str | None = None

        try:
            for page in range(1, pages_limit + 1):
                self._soft_mode.check(adapter.name)
                url = adapter.build_search_url(code, page)
                if getattr(adapter, "uses_remote_fetch", False):
                    # Data provider (Apify): the actor does the fetching, we get a JSON dataset.
                    html = await adapter.fetch_remote(url, code)
                else:
                    html = await self._fetcher.fetch(
                        url,
                        source=adapter.name,
                        country=code,
                        min_interval_seconds=adapter.min_interval_seconds,
                        interval_multiplier=self._soft_mode.interval_multiplier(adapter.name),
                    )
                pages_fetched += 1
                parsed = adapter.parse_search_page(html, url, code)
                self._soft_mode.record_success(adapter.name)

                page_listings = parsed.listings
                if cleaned_query:
                    page_listings = [
                        listing
                        for listing in page_listings
                        if matches_query(listing.model_dump(), cleaned_query)
                    ]
                listings_seen += len(page_listings)
                seen_ids.update(listing.source_listing_id for listing in page_listings)
                for listing in page_listings:
                    if not await self._save_listing(listing, counts, notify=notify):
                        # Not "seen": a copy stored before the rule existed is retired by a full sweep.
                        seen_ids.discard(listing.source_listing_id)

                if not parsed.has_next or not parsed.listings:
                    reached_last_page = not parsed.has_next
                    break
        except SourcePaused as exc:
            status = "paused"
            error = str(exc)
        except RobotsDisallowed as exc:
            status = "robots_disallowed"
            error = str(exc)
        except FetchBlocked as exc:
            status = "blocked"
            error = str(exc)
            self._soft_mode.record_failure(adapter.name, str(exc))
        except FetchFailed as exc:
            status = "error"
            error = str(exc)
            self._soft_mode.record_failure(adapter.name, str(exc))
        except Exception as exc:  # keep one broken source from stopping the whole run
            logger.exception("Unexpected scrape error for %s", adapter.name)
            status = "error"
            error = f"{type(exc).__name__}: {exc}"
            self._soft_mode.record_failure(adapter.name, error)

        # A full unfiltered sweep that reached the last page is a trustworthy snapshot of the
        # source: listings not seen this run are gone and are hidden from the API and mirror.
        if status == "ok" and not cleaned_query and reached_last_page and listings_seen > 0:
            try:
                stale = self._repository.deactivate_stale_listings(
                    adapter.name, code, seen_before=started, keep_ids=seen_ids
                )
            except Exception:
                stale = []
                logger.exception(
                    "listing_deactivation_failed",
                    extra={"event": "listing_deactivation_failed", "source": adapter.name},
                )
            deactivated = len(stale)
            counts.saved.extend(stale)

        await self._mirror(adapter.name, counts.saved)

        return self._finish_run(
            run_id,
            adapter.name,
            code,
            status=status,
            error=error,
            pages_fetched=pages_fetched,
            listings_seen=listings_seen,
            deactivated=deactivated,
            counts=counts,
            started=started,
            duration_ms=round((time.perf_counter() - perf_started) * 1000, 1),
        )

    async def _save_listing(self, listing: Listing, counts: _SaveCounts, *, notify: bool) -> bool:
        """Quality check, storage and alerts for one listing. False when the quality agent refuses it."""
        # Quality agent: what is not a vehicle for sale is never saved.
        verdict = quality_check(listing)
        if verdict.action == QualityAction.REJECT:
            counts.rejected += 1
            key = reason_key(verdict.reason)
            counts.rejected_reasons[key] = counts.rejected_reasons.get(key, 0) + 1
            logger.info(
                "listing_rejected_by_quality",
                extra={
                    "event": "listing_rejected_by_quality",
                    "source": listing.source,
                    "source_id": listing.source_listing_id,
                    "reason": verdict.reason,
                },
            )
            return False
        if verdict.fixes:
            listing = type(listing)(
                **{**listing.model_dump(), **verdict.fixes, "fingerprint": "", "dedup_hash": ""}
            )
        outcome, price_changed = self._repository.upsert_listing(listing)
        if outcome == "created":
            counts.created += 1
            counts.saved.append(listing.model_dump())
            if notify and self._alerts is not None:
                try:
                    await self._alerts.on_listing_created(listing)
                except Exception:
                    logger.exception(
                        "alert_processing_failed",
                        extra={
                            "event": "alert_processing_failed",
                            "source": listing.source,
                            "source_id": listing.source_listing_id,
                        },
                    )
        elif outcome == "duplicate":
            counts.duplicates += 1
        else:
            counts.updated += 1
            counts.saved.append(listing.model_dump())
        if price_changed:
            counts.price_changes += 1
        return True

    async def _mirror(self, source: str, listings: list[dict[str, Any]]) -> None:
        if self._firestore_sync is None or not listings or not getattr(self._firestore_sync, "enabled", True):
            return
        try:
            sync_result = await self._firestore_sync.sync_listings(listings)
            logger.info(
                "firestore_sync_finished",
                extra={
                    "event": "firestore_sync_finished",
                    "source": source,
                    "synced": sync_result.get("synced", 0),
                    "failed": sync_result.get("failed", 0),
                },
            )
        except Exception:
            logger.exception(
                "firestore_sync_failed",
                extra={"event": "firestore_sync_failed", "source": source},
            )

    def _finish_run(
        self,
        run_id: int,
        source: str,
        country: str,
        *,
        status: str,
        error: str | None,
        pages_fetched: int,
        listings_seen: int,
        deactivated: int,
        counts: _SaveCounts,
        started: Any,
        duration_ms: float,
    ) -> ScrapeRunSummary:
        finished = utcnow()
        self._repository.finish_scrape_run(
            run_id,
            status=status,
            pages_fetched=pages_fetched,
            listings_seen=listings_seen,
            listings_created=counts.created,
            listings_updated=counts.updated,
            listings_duplicates=counts.duplicates,
            price_changes=counts.price_changes,
            error=error,
            finished_at=finished,
        )
        self._repository.save_source_state(source, self._soft_mode.snapshot(source))
        logger.info(
            "scrape_run_finished",
            extra={
                "event": "scrape_run",
                "source": source,
                "country": country,
                "status": status,
                "pages_fetched": pages_fetched,
                "listings_seen": listings_seen,
                "listings_created": counts.created,
                "listings_updated": counts.updated,
                "listings_duplicates": counts.duplicates,
                "listings_deactivated": deactivated,
                "listings_rejected": counts.rejected,
                "rejected_reasons": counts.rejected_reasons,
                "price_changes": counts.price_changes,
                "duration_ms": duration_ms,
                "error": error,
            },
        )
        return ScrapeRunSummary(
            run_id=run_id,
            source=source,
            country=country,
            status=status,
            pages_fetched=pages_fetched,
            listings_seen=listings_seen,
            listings_created=counts.created,
            listings_updated=counts.updated,
            listings_duplicates=counts.duplicates,
            price_changes=counts.price_changes,
            listings_rejected=counts.rejected,
            error=error,
            started_at=started,
            finished_at=finished,
        )

    async def _watched_brands(self, adapter: SourceAdapter) -> list[str]:
        """Pages to follow for the enabled alerts: [""] = one page for all cars, [] = nobody is waiting."""
        country = adapter.default_country
        rules = [
            rule
            for rule in await self._waiting_rules()
            if (not rule.get("countries") or country in rule["countries"])
            and (not rule.get("sources") or adapter.name in rule["sources"])
        ]
        if not rules:
            return []
        if adapter.newest_scan == "category":
            return [""]
        brands = dict.fromkeys(brand for rule in rules for brand in alert_brands(rule))
        return [brand for brand in brands if (adapter.name, brand) not in self._missing_brand_pages]

    async def _waiting_rules(self) -> list[dict[str, Any]]:
        """A rule left behind by an ended trial must not keep a brand page watched."""
        if self._alerts is None:
            return self._repository.list_enabled_alerts()
        return await self._alerts.active_rules()

    async def scan_newest(self, source: str) -> ScrapeRunSummary | None:
        """Read only the adverts published since the last scan, for the alerts that are waiting.

        Returns None without any request when no enabled alert concerns this source.
        """
        adapter = resolve_adapter(self._adapters, source)
        brands = await self._watched_brands(adapter)
        if not brands:
            return None
        code = adapter.default_country
        started = utcnow()
        perf_started = time.perf_counter()
        run_id = self._repository.create_scrape_run(adapter.name, code, "", started)
        counts = _SaveCounts()
        pages_fetched = 0
        listings_seen = 0
        status = "ok"
        error: str | None = None

        for brand in brands:

            async def load(page: int, brand: str = brand) -> list[Listing]:
                nonlocal pages_fetched
                self._soft_mode.check(adapter.name)
                url = adapter.build_newest_url(brand, page)
                html = await self._fetcher.fetch(
                    url,
                    source=adapter.name,
                    country=code,
                    min_interval_seconds=adapter.min_interval_seconds,
                    interval_multiplier=self._soft_mode.interval_multiplier(adapter.name),
                )
                pages_fetched += 1
                self._soft_mode.record_success(adapter.name)
                return adapter.parse_search_page(html, url, code).listings

            state = self._fronts.setdefault((adapter.name, brand), FrontState())
            try:
                fresh = await NewestScanner(load, state).scan()
                listings_seen += len(fresh)
                for listing in fresh:
                    await self._save_listing(listing, counts, notify=True)
            except FrontNotFound as exc:
                status, error = "error", f"{brand or 'all'}: {exc}"
            except SourcePaused as exc:
                status, error = "paused", str(exc)
                break
            except RobotsDisallowed as exc:
                status, error = "robots_disallowed", str(exc)
                break
            except (FetchBlocked, FetchFailed) as exc:
                if brand and getattr(exc, "reason", "") == "HTTP 404":
                    # This site has no page for the brand: not a fault of the source.
                    self._missing_brand_pages.add((adapter.name, brand))
                    continue
                status = "blocked" if isinstance(exc, FetchBlocked) else "error"
                error = str(exc)
                self._soft_mode.record_failure(adapter.name, error)
                break
            except Exception as exc:  # keep one broken source from stopping the watch
                logger.exception("Unexpected newest-scan error for %s", adapter.name)
                status, error = "error", f"{type(exc).__name__}: {exc}"
                self._soft_mode.record_failure(adapter.name, error)
                break

        await self._mirror(adapter.name, counts.saved)
        return self._finish_run(
            run_id,
            adapter.name,
            code,
            status=status,
            error=error,
            pages_fetched=pages_fetched,
            listings_seen=listings_seen,
            deactivated=0,
            counts=counts,
            started=started,
            duration_ms=round((time.perf_counter() - perf_started) * 1000, 1),
        )

    async def scrape_many(
        self,
        sources: list[str] | None = None,
        countries: list[str] | None = None,
        query: str = "",
        max_pages: int = 1,
        *,
        notify: bool = True,
    ) -> list[ScrapeRunSummary]:
        if sources:
            selected = [resolve_adapter(self._adapters, name) for name in sources]
            # Preserve order but drop duplicates.
            seen: set[str] = set()
            adapters: list[SourceAdapter] = []
            for adapter in selected:
                if adapter.name not in seen:
                    seen.add(adapter.name)
                    adapters.append(adapter)
        else:
            adapters = list(self._adapters.values())

        requested_countries = [clean_text(c).upper() for c in (countries or []) if clean_text(c)]
        summaries: list[ScrapeRunSummary] = []
        for adapter in adapters:
            if requested_countries:
                supported = [code for code in requested_countries if adapter.supports(code)]
                if not supported:
                    now = utcnow()
                    summaries.append(
                        ScrapeRunSummary(
                            source=adapter.name,
                            country=",".join(requested_countries),
                            status="unsupported_country",
                            error=f"source '{adapter.name}' supports: {', '.join(adapter.countries)}",
                            started_at=now,
                            finished_at=now,
                        )
                    )
                    continue
            else:
                supported = [adapter.default_country]
            for code in supported:
                summaries.append(await self.scrape_source(adapter.name, code, query, max_pages, notify=notify))
        return summaries
