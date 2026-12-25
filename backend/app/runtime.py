from __future__ import annotations

import inspect
from dataclasses import dataclass
from typing import Any

from .config import Settings, get_settings
from .core.client_rate_limit import ClientRateLimiter
from .core.firebase import resolve_firebase_project_id
from .core.firebase_auth import FirebaseTokenVerifier
from .core.http import HttpFetcher
from .core.rate_limit import RateLimiter
from .core.robots import RobotsService
from .core.soft_mode import SoftModeController
from .services.account_deletion import AccountDeletionService
from .services.ai import AiService
from .services.alerts import AlertService
from .services.billing import BillingService
from .services.entitlements import EntitlementService
from .services.firestore_sync import FirestoreSyncService
from .sources.portals import build_portals
from .services.browsers import AlertBrowsers
from .services.followed import FollowedAdverts
from .services.rule_store import FirestoreRuleStore
from .services.sales import SalesDesk
from .services.scraper_service import ScrapeService
from .services.trial import TrialService
from .services.web_search import WebSearchService
from .sources.registry import build_adapters
from .storage.repository import Repository


@dataclass
class Runtime:
    settings: Settings
    repository: Repository
    soft_mode: SoftModeController
    rate_limiter: RateLimiter
    robots: RobotsService
    fetcher: Any
    service: ScrapeService
    alerts: AlertService
    entitlements: EntitlementService | None = None
    token_verifier: Any = None
    firestore_sync: FirestoreSyncService | None = None
    rule_store: FirestoreRuleStore | None = None
    billing: BillingService | None = None
    account_deletion: AccountDeletionService | None = None
    trial: TrialService | None = None
    sales: SalesDesk | None = None
    followed: FollowedAdverts | None = None
    browsers: AlertBrowsers | None = None
    ai: AiService | None = None
    ai_limiter: ClientRateLimiter | None = None
    web_search: WebSearchService | None = None
    web_limiter: ClientRateLimiter | None = None

    async def aclose(self) -> None:
        if self.web_search is not None:
            await self.web_search.aclose()
        close = getattr(self.fetcher, "aclose", None)
        if close is not None:
            result = close()
            if inspect.isawaitable(result):
                await result
        close_alerts = getattr(self.alerts, "aclose", None)
        if close_alerts is not None:
            result = close_alerts()
            if inspect.isawaitable(result):
                await result
        if self.firestore_sync is not None:
            await self.firestore_sync.aclose()
        if self.rule_store is not None:
            await self.rule_store.aclose()
        if self.billing is not None:
            await self.billing.aclose()
        if self.account_deletion is not None:
            await self.account_deletion.aclose()
        if self.trial is not None:
            await self.trial.aclose()
        if self.ai is not None:
            await self.ai.aclose()
        close_entitlements = getattr(self.entitlements, "aclose", None)
        if close_entitlements is not None:
            result = close_entitlements()
            if inspect.isawaitable(result):
                await result
        close_verifier = getattr(self.token_verifier, "aclose", None)
        if close_verifier is not None:
            result = close_verifier()
            if inspect.isawaitable(result):
                await result
        self.repository.close()


async def _missing_robots(url: str) -> tuple[int, str]:
    return 0, ""


def build_runtime(
    settings: Settings | None = None,
    *,
    fetcher: Any = None,
    repository: Repository | None = None,
    alert_notifier: Any = None,
    firestore_sync: FirestoreSyncService | None = None,
    entitlements: Any = None,
    token_verifier: Any = None,
    rule_store: FirestoreRuleStore | None = None,
    billing: BillingService | None = None,
    account_deletion: AccountDeletionService | None = None,
    trial: TrialService | None = None,
    sales: SalesDesk | None = None,
    ai: AiService | None = None,
) -> Runtime:
    settings = settings or get_settings()
    repository = repository or Repository(settings.database_path)
    soft_mode = SoftModeController(
        slow_after_failures=settings.soft_slow_after_failures,
        pause_after_failures=settings.soft_pause_after_failures,
        cooldown_seconds=settings.soft_cooldown_seconds,
        slow_multiplier=settings.soft_slow_multiplier,
        slow_duration_seconds=settings.soft_slow_duration_seconds,
    )
    for state in repository.list_source_states():
        soft_mode.restore(state["source"], state)

    rate_limiter = RateLimiter(
        jitter_seconds=settings.jitter_seconds,
        initial_next_allowed=repository.load_rate_limits(),
        on_update=repository.save_rate_limit,
    )
    fetcher_obj = fetcher or HttpFetcher(
        settings,
        soft_mode=soft_mode,
        rate_limiter=rate_limiter,
    )
    robots_fetch = getattr(fetcher_obj, "fetch_robots_text", None) or _missing_robots
    robots = RobotsService(
        robots_fetch,
        user_agent=settings.user_agent,
        ttl_seconds=settings.robots_cache_ttl_seconds,
        enabled=settings.robots_enforce,
    )
    set_robots = getattr(fetcher_obj, "set_robots", None)
    if set_robots is not None:
        set_robots(robots)

    entitlements = entitlements or EntitlementService(settings)
    if token_verifier is None:
        token_verifier = FirebaseTokenVerifier(
            resolve_firebase_project_id(
                credentials_file=settings.firebase_credentials_file,
                credentials_json=settings.firebase_credentials_json_value,
                project_id=settings.firebase_project_id,
            )
        )
    browsers = AlertBrowsers(settings, entitlements)
    alert_service = AlertService(
        repository,
        settings,
        notifier=alert_notifier,
        entitlements=entitlements,
        browsers=browsers,
    )
    if firestore_sync is None and settings.firestore_sync_enabled:
        firestore_sync = FirestoreSyncService(settings, repository)
    if rule_store is None and settings.alert_rules_firestore_enabled:
        rule_store = FirestoreRuleStore(settings, repository)
    service = ScrapeService(
        settings=settings,
        adapters=build_adapters(settings),
        repository=repository,
        fetcher=fetcher_obj,
        soft_mode=soft_mode,
        alerts=alert_service,
        firestore_sync=firestore_sync,
    )
    billing = billing or BillingService(settings, entitlements)
    trial = trial or TrialService(settings, entitlements, billing)
    followed = FollowedAdverts(settings, entitlements, fetcher_obj, alert_service.notifier)
    return Runtime(
        settings=settings,
        repository=repository,
        soft_mode=soft_mode,
        rate_limiter=rate_limiter,
        robots=robots,
        fetcher=fetcher_obj,
        service=service,
        alerts=alert_service,
        entitlements=entitlements,
        token_verifier=token_verifier,
        firestore_sync=firestore_sync,
        rule_store=rule_store,
        billing=billing,
        account_deletion=account_deletion
        or AccountDeletionService(settings, repository, entitlements, billing, rule_store, followed, browsers),
        trial=trial,
        sales=sales
        or SalesDesk(settings, repository, entitlements, billing, trial, alert_service.notifier),
        followed=followed,
        browsers=browsers,
        ai=ai or AiService(settings, entitlements),
        ai_limiter=ClientRateLimiter(settings.ai_requests_per_minute),
        web_search=WebSearchService(
            service.adapters, repository, fetcher_obj, soft_mode, portals=build_portals(), rate_limiter=rate_limiter
        ),
        web_limiter=ClientRateLimiter(settings.web_searches_per_minute),
    )
