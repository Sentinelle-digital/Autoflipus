from __future__ import annotations

import asyncio
import logging
import time
import uuid
from contextlib import asynccontextmanager, suppress
from typing import Any

from fastapi.responses import JSONResponse
from fastapi import FastAPI, Response
from fastapi.middleware.cors import CORSMiddleware

from .api.account import router as account_router
from .api.ai import router as ai_router
from .api.billing import public_router as billing_public_router
from .api.billing import router as billing_router
from .api.legal import router as legal_router
from .api.routes import router as api_router
from .api.web import router as web_router
from .core.client_rate_limit import ClientRateLimiter, client_ip_of
from .config import Settings, get_settings
from .core.logging import configure_logging
from .runtime import Runtime, build_runtime
from .services.browsers import AlertBrowsers
from .services.rule_store import FirestoreRuleStore
from .services.scheduler import ScrapeScheduler
from .storage.repository import Repository

logger = logging.getLogger(__name__)


async def _restore(store: FirestoreRuleStore | AlertBrowsers) -> None:
    """Retry until the stored alerts are back; their routes answer 503 in the meantime."""
    delay = 5.0
    while not store.ready:
        try:
            await store.restore()
        except Exception as exc:
            logger.warning(
                "alert_rules_restore_failed",
                extra={"event": "alert_rules_restore_failed", "error": str(exc)[:200]},
            )
            await asyncio.sleep(delay)
            delay = min(delay * 2, 300.0)


async def _announce_opening(runtime: Runtime) -> None:
    """The phones to notify are known once the alert rules are back."""
    while runtime.rule_store is not None and not runtime.rule_store.ready:
        await asyncio.sleep(2)
    try:
        await runtime.sales.announce_opening()
    except Exception as exc:  # The next start tries again with the people not told yet.
        logger.warning("opening_not_announced", extra={"event": "opening_not_announced", "error": str(exc)[:200]})


def create_app(
    settings: Settings | None = None,
    *,
    fetcher=None,
    repository: Repository | None = None,
    alert_notifier=None,
    firestore_sync=None,
    entitlements=None,
    token_verifier=None,
    rule_store: FirestoreRuleStore | None = None,
    billing=None,
    account_deletion=None,
    trial=None,
    sales=None,
    ai=None,
) -> FastAPI:
    app_settings = settings or get_settings()

    @asynccontextmanager
    async def lifespan(app: FastAPI):
        configure_logging(app_settings.log_level, app_settings.log_json)
        if app_settings.is_dev_mode:
            logger.warning("Development mode enabled: X-API-Key is not required")
        elif not app_settings.api_key:
            logger.warning(
                "AUTOFLIP_API_KEY is not set: all /v1 endpoints will return 401 "
                "until a key is configured (or use explicit development mode)"
            )
        runtime = build_runtime(
            app_settings,
            fetcher=fetcher,
            repository=repository,
            alert_notifier=alert_notifier,
            firestore_sync=firestore_sync,
            entitlements=entitlements,
            token_verifier=token_verifier,
            rule_store=rule_store,
            billing=billing,
            account_deletion=account_deletion,
            trial=trial,
            sales=sales,
            ai=ai,
        )
        app.state.runtime = runtime
        background: list[asyncio.Task] = []
        if runtime.rule_store is not None:
            background.append(asyncio.create_task(_restore(runtime.rule_store), name="alert-rules-restore"))
        if not runtime.browsers.ready:
            background.append(asyncio.create_task(_restore(runtime.browsers), name="alert-browsers-restore"))
        if runtime.billing.live:
            background.append(asyncio.create_task(_announce_opening(runtime), name="announce-opening"))
        background.append(asyncio.create_task(runtime.ai.check(), name="ai-check"))
        if app_settings.scheduler_enabled:
            background.append(asyncio.create_task(runtime.followed.run(), name="followed-adverts"))
            scheduler = ScrapeScheduler(runtime.service, app_settings)
            background.append(asyncio.create_task(scheduler.run(), name="autoflip-scraper-scheduler"))
            logger.info(
                "scheduler_started",
                extra={
                    "event": "scheduler_started",
                    "interval_minutes": app_settings.scheduler_interval_minutes,
                    "source_intervals": app_settings.scheduler_source_intervals,
                },
            )
        try:
            yield
        finally:
            for task in background:
                task.cancel()
                with suppress(asyncio.CancelledError):
                    await task
            await runtime.aclose()

    app = FastAPI(
        title=app_settings.app_name,
        version=app_settings.version,
        description="Backend de scraping d'annonces automobiles publiques pour AutoFlip Pro.",
        lifespan=lifespan,
        docs_url="/docs" if app_settings.is_dev_mode else None,
        redoc_url="/redoc" if app_settings.is_dev_mode else None,
        openapi_url="/openapi.json" if app_settings.is_dev_mode else None,
    )
    limiter = ClientRateLimiter(app_settings.api_rate_limit_per_minute)

    @app.middleware("http")
    async def security_headers_and_rate_limit(request, call_next):
        if request.url.path.startswith("/v1/") and limiter.enabled:
            client_ip = client_ip_of(
                request,
                trust_forwarded_for=app_settings.trust_forwarded_for,
                client_ip_header=app_settings.client_ip_header,
            )
            if not limiter.allow(client_ip):
                return JSONResponse({"detail": "rate_limited"}, status_code=429, headers={"Retry-After": "60"})
        response = await call_next(request)
        response.headers.setdefault("X-Content-Type-Options", "nosniff")
        response.headers.setdefault("X-Frame-Options", "DENY")
        response.headers.setdefault("Referrer-Policy", "no-referrer")
        response.headers.setdefault("Cache-Control", "no-store")
        return response

    @app.middleware("http")
    async def request_logging(request, call_next):
        request_id = (request.headers.get("X-Request-ID") or "").strip()[:64] or uuid.uuid4().hex
        started = time.perf_counter()
        try:
            response = await call_next(request)
        except Exception:
            logger.exception(
                "http_request_failed",
                extra={
                    "event": "http_request",
                    "request_id": request_id,
                    "method": request.method,
                    "path": request.url.path,
                    "status": 500,
                    "duration_ms": round((time.perf_counter() - started) * 1000, 1),
                },
            )
            raise
        response.headers["X-Request-ID"] = request_id
        logger.info(
            "http_request",
            extra={
                "event": "http_request",
                "request_id": request_id,
                "method": request.method,
                "path": request.url.path,
                "status": response.status_code,
                "duration_ms": round((time.perf_counter() - started) * 1000, 1),
            },
        )
        return response

    # Added last, so that it also covers the refusals of the rate limit.
    if app_settings.cors_origins.strip():
        origins = [origin.strip() for origin in app_settings.cors_origins.split(",") if origin.strip()]
        app.add_middleware(
            CORSMiddleware,
            allow_origins=origins or ["*"],
            allow_credentials=False,
            allow_methods=["*"],
            allow_headers=["*"],
        )

    app.include_router(api_router)
    app.include_router(account_router)
    app.include_router(ai_router)
    app.include_router(web_router)
    app.include_router(billing_router)
    app.include_router(billing_public_router)
    app.include_router(legal_router)

    @app.get("/")
    def root() -> dict[str, str]:
        return {
            "name": app_settings.app_name,
            "version": app_settings.version,
            **({"docs": "/docs"} if app_settings.is_dev_mode else {}),
            "health": "/health",
        }

    def _health_payload() -> tuple[dict[str, Any], bool]:
        runtime = app.state.runtime
        database_ok = runtime.repository.ping()
        payload = {
            "status": "ok" if database_ok else "degraded",
            "version": app_settings.version,
            "database": "ok" if database_ok else "error",
            "proxy_configured": app_settings.proxy_configured,
            "auth_mode": "development" if app_settings.is_dev_mode else "api_key",
            "scheduler_enabled": bool(app_settings.scheduler_enabled),
            "firestore_sync_enabled": bool(app_settings.firestore_sync_enabled),
            "alert_rules": "local" if runtime.rule_store is None else ("ready" if runtime.rule_store.ready else "loading"),
            "plan_enforcement_enabled": bool(app_settings.plan_enforcement_enabled),
            "billing": "off" if not runtime.billing.configured else ("live" if runtime.billing.live else "test"),
            # Names only. Empty = sales can be opened with AUTOFLIP_SALES_OPEN.
            "sales_missing": runtime.billing.missing_to_open,
            "followed_adverts": runtime.followed.count if runtime.followed.ready else "loading",
            "ai": runtime.ai.state,
            "sources_total": len(runtime.service.adapters),
        }
        return payload, database_ok

    @app.get("/health")
    def health(response: Response) -> dict[str, Any]:
        payload, ok = _health_payload()
        if not ok:
            response.status_code = 503
        return payload

    @app.get("/health/ready")
    def health_ready(response: Response) -> dict[str, Any]:
        payload, ok = _health_payload()
        if not ok:
            response.status_code = 503
        return payload

    return app


app = create_app()
