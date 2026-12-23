from __future__ import annotations

import logging
import time
from typing import Any

from ..config import Settings
from ..core.errors import FetchBlocked, FetchFailed, RobotsDisallowed, SourcePaused
from ..core.normalize import clean_text, matches_query
from ..core.quality import QualityAction, check as quality_check, reason_key
from ..core.soft_mode import SoftModeController
from ..models import ScrapeRunSummary, utcnow
from ..sources.base import SourceAdapter
from ..sources.registry import resolve_adapter, resolve_source_name
from ..storage.repository import Repository

logger = logging.getLogger(__name__)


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
        seen_listings: list[Any] = []
        seen_ids: set[str] = set()
        reached_last_page = False
        deactivated = 0
        created = 0
        updated = 0
        duplicates = 0
        price_changes = 0
        rejected = 0
        rejected_reasons: dict[str, int] = {}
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
                    # Quality agent: what is not a vehicle for sale is never saved.
                    verdict = quality_check(listing)
                    if verdict.action == QualityAction.REJECT:
                        rejected += 1
                        key = reason_key(verdict.reason)
                        rejected_reasons[key] = rejected_reasons.get(key, 0) + 1
                        # Not "seen": a copy stored before the rule existed is retired by a full sweep.
                        seen_ids.discard(listing.source_listing_id)
                        logger.info(
                            "listing_rejected_by_quality",
                            extra={
                                "event": "listing_rejected_by_quality",
                                "source": adapter.name,
                                "source_id": listing.source_listing_id,
                                "reason": verdict.reason,
                            },
                        )
                        continue
                    if verdict.fixes:
                        listing = type(listing)(
                            **{**listing.model_dump(), **verdict.fixes, "fingerprint": "", "dedup_hash": ""}
                        )
                    outcome, price_changed = self._repository.upsert_listing(listing)
                    if outcome == "created":
                        created += 1
                        seen_listings.append(listing.model_dump())
                        if self._alerts is not None:
                            try:
                                await self._alerts.on_listing_created(listing)
                            except Exception:
                                logger.exception(
                                    "alert_processing_failed",
                                    extra={
                                        "event": "alert_processing_failed",
                                        "source": adapter.name,
                                        "source_id": listing.source_listing_id,
                                    },
                                )
                    elif outcome == "duplicate":
                        duplicates += 1
                    else:
                        updated += 1
                        seen_listings.append(listing.model_dump())
                    if price_changed:
                        price_changes += 1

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
            seen_listings.extend(stale)

        if self._firestore_sync is not None and seen_listings and getattr(self._firestore_sync, "enabled", True):
            try:
                sync_result = await self._firestore_sync.sync_listings(seen_listings)
                logger.info(
                    "firestore_sync_finished",
                    extra={
                        "event": "firestore_sync_finished",
                        "source": adapter.name,
                        "synced": sync_result.get("synced", 0),
                        "failed": sync_result.get("failed", 0),
                    },
                )
            except Exception:
                logger.exception(
                    "firestore_sync_failed",
                    extra={"event": "firestore_sync_failed", "source": adapter.name},
                )

        finished = utcnow()
        self._repository.finish_scrape_run(
            run_id,
            status=status,
            pages_fetched=pages_fetched,
            listings_seen=listings_seen,
            listings_created=created,
            listings_updated=updated,
            listings_duplicates=duplicates,
            price_changes=price_changes,
            error=error,
            finished_at=finished,
        )
        self._repository.save_source_state(adapter.name, self._soft_mode.snapshot(adapter.name))
        logger.info(
            "scrape_run_finished",
            extra={
                "event": "scrape_run",
                "source": adapter.name,
                "country": code,
                "status": status,
                "pages_fetched": pages_fetched,
                "listings_seen": listings_seen,
                "listings_created": created,
                "listings_updated": updated,
                "listings_duplicates": duplicates,
                "listings_deactivated": deactivated,
                "listings_rejected": rejected,
                "rejected_reasons": rejected_reasons,
                "price_changes": price_changes,
                "duration_ms": round((time.perf_counter() - perf_started) * 1000, 1),
                "error": error,
            },
        )

        return ScrapeRunSummary(
            run_id=run_id,
            source=adapter.name,
            country=code,
            status=status,
            pages_fetched=pages_fetched,
            listings_seen=listings_seen,
            listings_created=created,
            listings_updated=updated,
            listings_duplicates=duplicates,
            price_changes=price_changes,
            listings_rejected=rejected,
            error=error,
            started_at=started,
            finished_at=finished,
        )

    async def scrape_many(
        self,
        sources: list[str] | None = None,
        countries: list[str] | None = None,
        query: str = "",
        max_pages: int = 1,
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
                summaries.append(await self.scrape_source(adapter.name, code, query, max_pages))
        return summaries
