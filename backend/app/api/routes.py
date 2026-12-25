from __future__ import annotations

import logging
import secrets
from datetime import datetime
from typing import Any

from fastapi import APIRouter, Depends, Header, HTTPException, Query, Request, Response

from ..core.firebase_auth import TokenVerificationError, TokenVerificationUnavailable
from ..core.normalize import clean_text
from ..models import AlertRuleCreate, AlertRuleFields, AlertRuleUpdate, ListingQuery, ListingSort, ScrapeRequest
from ..services.alerts import alert_public, alert_rule_row
from ..services.rule_store import RuleStoreError
from ..sources.registry import resolve_source_name
from .serializers import serialize_listing

logger = logging.getLogger(__name__)

# What the web app calls. Everything else keeps asking for the app key.
SIGNED_IN_PATHS = ("/v1/web/", "/v1/account", "/v1/alerts", "/v1/alert-events")


async def require_api_key(
    request: Request,
    x_api_key: str | None = Header(default=None),
    authorization: str | None = Header(default=None),
) -> None:
    """Require X-API-Key in production. Dev mode must be enabled explicitly.

    The web app has no key to hide in a page: a signed-in Firebase account is enough
    instead, on the routes that work for one account.
    """
    settings = request.app.state.runtime.settings
    if settings.is_dev_mode:
        return
    expected = settings.api_key
    supplied = (x_api_key or "").strip()
    if (
        not supplied
        and settings.plan_enforcement_enabled
        and request.url.path.startswith(SIGNED_IN_PATHS)
        and _bearer_token(authorization)
    ):
        await authenticated_uid(request.app.state.runtime, authorization)
        return
    if (
        not expected
        or not supplied
        or not secrets.compare_digest(supplied.encode("utf-8"), expected.encode("utf-8"))
    ):
        logger.warning(
            "api_auth_failed",
            extra={"event": "api_auth_failed", "path": request.url.path, "key_present": bool(supplied)},
        )
        raise HTTPException(
            status_code=401,
            detail="invalid or missing X-API-Key",
            headers={"WWW-Authenticate": "ApiKey"},
        )


def listing_query(
    q: str = "",
    country: str | None = None,
    source: list[str] | None = Query(default=None),
    brand: str | None = None,
    model: str | None = None,
    fuel: str | None = None,
    gearbox: str | None = None,
    body_type: str | None = None,
    min_price: float | None = Query(default=None, ge=0),
    max_price: float | None = Query(default=None, ge=0),
    min_year: int | None = Query(default=None, ge=1950, le=2039),
    max_year: int | None = Query(default=None, ge=1950, le=2039),
    min_mileage_km: int | None = Query(default=None, ge=0),
    max_mileage_km: int | None = Query(default=None, ge=0),
    updated_since: datetime | None = None,
    sort: ListingSort = "recent",
    page: int = Query(default=1, ge=1),
    page_size: int = Query(default=25, ge=1, le=100),
) -> ListingQuery:
    if min_price is not None and max_price is not None and min_price > max_price:
        raise HTTPException(status_code=422, detail="min_price must be less than or equal to max_price")
    if min_year is not None and max_year is not None and min_year > max_year:
        raise HTTPException(status_code=422, detail="min_year must be less than or equal to max_year")
    if min_mileage_km is not None and max_mileage_km is not None and min_mileage_km > max_mileage_km:
        raise HTTPException(
            status_code=422,
            detail="min_mileage_km must be less than or equal to max_mileage_km",
        )
    sources = None
    if source:
        sources = sorted({resolve_source_name(item) for item in source if clean_text(item)})
    return ListingQuery(
        query=clean_text(q),
        country=clean_text(country).upper() or None,
        sources=sources,
        brand=clean_text(brand) or None,
        model=clean_text(model) or None,
        fuel=clean_text(fuel) or None,
        gearbox=clean_text(gearbox) or None,
        body_type=clean_text(body_type) or None,
        min_price=min_price,
        max_price=max_price,
        min_year=min_year,
        max_year=max_year,
        min_mileage_km=min_mileage_km,
        max_mileage_km=max_mileage_km,
        updated_since=updated_since,
        sort=sort,
        page=page,
        page_size=page_size,
    )


def _ensure_known_alert_sources(sources: list[str], adapters: dict[str, Any]) -> None:
    unknown = [source for source in sources if source not in adapters]
    if unknown:
        raise HTTPException(status_code=422, detail=f"unknown alert source(s): {', '.join(unknown)}")


async def require_server_alerts(runtime: Any, user_id: str) -> None:
    entitlements = getattr(runtime, "entitlements", None)
    if entitlements is None:
        return
    if not await entitlements.can_use_server_alerts(user_id):
        raise HTTPException(
            status_code=403,
            detail="plan_upgrade_required: les alertes serveur sont réservées aux plans Pro et Business.",
        )


async def _require_alert_room(runtime: Any, user_id: str, rule_id: int | None = None) -> None:
    """Keep the small server free: a limit per account, then a common one for trial accounts."""
    settings = runtime.settings
    if not settings.plan_enforcement_enabled or not user_id:
        return
    others = [rule for rule in runtime.repository.list_enabled_alerts() if rule["id"] != rule_id]
    if sum(1 for rule in others if rule.get("user_id") == user_id) >= settings.alert_rules_per_user:
        raise HTTPException(status_code=409, detail="alert_limit_reached")
    if len(others) < settings.alert_rules_trial_cap:
        return
    # Rules left by ended trials do not count.
    if len([rule for rule in await runtime.alerts.active_rules() if rule["id"] != rule_id]) < (
        settings.alert_rules_trial_cap
    ):
        return
    if await runtime.entitlements.is_trial(user_id):
        raise HTTPException(status_code=409, detail="alert_server_full")


def _bearer_token(authorization: str | None) -> str:
    scheme, _, token = (authorization or "").strip().partition(" ")
    if scheme.lower() != "bearer":
        return ""
    return token.strip()


async def authenticated_uid(runtime: Any, authorization: str | None) -> str:
    """Vérifie le jeton Firebase ID et renvoie l'uid authentifié (jamais le userId du corps)."""
    token = _bearer_token(authorization)
    if not token:
        raise HTTPException(
            status_code=401,
            detail="firebase_token_required: authentification Firebase requise pour gérer les alertes serveur.",
            headers={"WWW-Authenticate": "Bearer"},
        )
    verifier = getattr(runtime, "token_verifier", None)
    if verifier is None:
        raise HTTPException(status_code=503, detail="firebase_auth_not_configured")
    try:
        return await verifier.verify(token)
    except TokenVerificationUnavailable as exc:
        logger.warning(
            "firebase_auth_unavailable",
            extra={"event": "firebase_auth_unavailable", "reason": str(exc)[:80]},
        )
        raise HTTPException(
            status_code=503,
            detail="firebase_auth_unavailable",
            headers={"Retry-After": "5"},
        ) from exc
    except TokenVerificationError as exc:
        logger.warning(
            "firebase_token_rejected",
            extra={"event": "firebase_token_rejected", "reason": str(exc)[:80]},
        )
        raise HTTPException(
            status_code=401,
            detail="invalid_firebase_token",
            headers={"WWW-Authenticate": "Bearer"},
        ) from exc


async def _alert_owner_uid(runtime: Any, authorization: str | None) -> str | None:
    """En mode contrôle des plans, exige un jeton Firebase et renvoie l'uid ; sinon None."""
    if not runtime.settings.plan_enforcement_enabled:
        return None
    return await authenticated_uid(runtime, authorization)


def _ensure_alert_owner(alert: dict[str, Any], uid: str | None) -> None:
    """Refuse une règle d'un autre compte, ou sans propriétaire, sous contrôle des plans."""
    if uid is None:
        return
    owner = clean_text(alert.get("user_id"))
    if not owner or owner != uid:
        raise HTTPException(
            status_code=403,
            detail="not_alert_owner: cette règle d'alerte n'appartient pas au compte authentifié.",
        )


def _event_page(
    repository: Any,
    *,
    alert_id: int | None,
    status: str | None,
    limit: int,
    offset: int,
    user_id: str | None = None,
) -> dict[str, Any]:
    events, total = repository.list_alert_events(
        alert_id=alert_id, status=status, limit=limit, offset=offset, user_id=user_id
    )
    return {
        "events": events,
        "total": total,
        "limit": limit,
        "offset": offset,
        "has_next": offset + len(events) < total,
    }


def _listing_page(query: ListingQuery, repository: Any) -> dict[str, Any]:
    items, total = repository.list_listings(query)
    total_pages = (total + query.page_size - 1) // query.page_size if total else 0
    return {
        "items": [serialize_listing(item) for item in items],
        "total": total,
        "page": query.page,
        "page_size": query.page_size,
        "total_pages": total_pages,
        "has_next": query.page < total_pages,
        "has_previous": query.page > 1,
    }


router = APIRouter(prefix="/v1", dependencies=[Depends(require_api_key)])


@router.get("/sources")
def list_sources(request: Request) -> dict[str, Any]:
    service = request.app.state.runtime.service
    return {
        "sources": service.sources_info(),
        "proxy_configured": request.app.state.runtime.settings.proxy_configured,
    }


@router.get("/sources/health")
def sources_health(request: Request) -> dict[str, Any]:
    service = request.app.state.runtime.service
    return {"sources": service.source_health()}


@router.get("/listings")
def list_listings(
    request: Request,
    query: ListingQuery = Depends(listing_query),
) -> dict[str, Any]:
    return _listing_page(query, request.app.state.runtime.repository)


@router.get("/listings/latest")
def latest_listings(
    request: Request,
    limit: int = Query(default=20, ge=1, le=100),
    source: list[str] | None = Query(default=None),
    country: str | None = None,
) -> dict[str, Any]:
    sources = None
    if source:
        sources = sorted({resolve_source_name(item) for item in source if clean_text(item)})
    query = ListingQuery(
        country=clean_text(country).upper() or None,
        sources=sources,
        sort="recent",
        page=1,
        page_size=limit,
    )
    return _listing_page(query, request.app.state.runtime.repository)


@router.get("/listings/search")
def search_listings(
    request: Request,
    query: ListingQuery = Depends(listing_query),
) -> dict[str, Any]:
    if not query.query:
        raise HTTPException(status_code=422, detail="q is required for /v1/listings/search")
    return _listing_page(query, request.app.state.runtime.repository)


@router.get("/listings/{source}/{listing_id}")
def get_listing(source: str, listing_id: str, request: Request) -> dict[str, Any]:
    repository = request.app.state.runtime.repository
    listing = repository.get_listing(resolve_source_name(source), listing_id)
    if listing is None:
        raise HTTPException(status_code=404, detail="listing not found")
    return serialize_listing(listing)


@router.get("/listings/{source}/{listing_id}/history")
def listing_history(source: str, listing_id: str, request: Request) -> dict[str, Any]:
    repository = request.app.state.runtime.repository
    normalized_source = resolve_source_name(source)
    listing = repository.get_listing(normalized_source, listing_id)
    if listing is None:
        raise HTTPException(status_code=404, detail="listing not found")
    return {
        "listing": serialize_listing(listing),
        "history": repository.price_history(normalized_source, listing_id),
    }


def _require_admin(request: Request, x_admin_token: str | None) -> None:
    """Routes opérateur : le jeton admin n'est jamais dans l'APK (la clé API, elle, est publique)."""
    settings = request.app.state.runtime.settings
    if settings.is_dev_mode:
        return
    expected = settings.admin_token.get_secret_value().strip()
    supplied = (x_admin_token or "").strip()
    if not expected or not supplied or not secrets.compare_digest(supplied.encode(), expected.encode()):
        raise HTTPException(status_code=403, detail="admin_token_required")


@router.post("/scrape")
async def run_scrape(
    payload: ScrapeRequest,
    request: Request,
    x_admin_token: str | None = Header(default=None),
) -> dict[str, Any]:
    _require_admin(request, x_admin_token)
    service = request.app.state.runtime.service
    try:
        summaries = await service.scrape_many(
            sources=payload.sources or None,
            countries=payload.countries,
            query=payload.query,
            max_pages=payload.max_pages,
        )
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
    return {"runs": [summary.model_dump(mode="json") for summary in summaries]}


@router.get("/scrape/runs")
def scrape_runs(
    request: Request,
    source: str | None = None,
    status: str | None = None,
    limit: int = Query(default=20, ge=1, le=100),
    offset: int = Query(default=0, ge=0),
) -> dict[str, Any]:
    repository = request.app.state.runtime.repository
    normalized_source = resolve_source_name(source) if clean_text(source) else None
    normalized_status = clean_text(status) or None
    runs = repository.list_scrape_runs(
        limit=limit,
        source=normalized_source,
        offset=offset,
        status=normalized_status,
    )
    total = repository.count_scrape_runs(source=normalized_source, status=normalized_status)
    return {
        "runs": runs,
        "total": total,
        "limit": limit,
        "offset": offset,
        "has_next": offset + len(runs) < total,
    }


def require_rules_ready(runtime: Any) -> None:
    """Before the rules are back from Firestore, "not found" would make the app create duplicates."""
    if runtime.rule_store is not None and not runtime.rule_store.ready:
        raise HTTPException(status_code=503, detail="alert_rules_loading", headers={"Retry-After": "10"})


def _rule_store_failed(exc: RuleStoreError) -> HTTPException:
    logger.warning("alert_rule_store_failed", extra={"event": "alert_rule_store_failed", "error": str(exc)[:200]})
    return HTTPException(status_code=503, detail="alert_rule_store_unavailable")


@router.post("/alerts", status_code=201)
async def create_alert(
    payload: AlertRuleCreate,
    request: Request,
    authorization: str | None = Header(default=None),
) -> dict[str, Any]:
    runtime = request.app.state.runtime
    require_rules_ready(runtime)
    data = payload.model_dump()
    owner_uid = clean_text(payload.user_id)
    if runtime.settings.plan_enforcement_enabled:
        owner_uid = await authenticated_uid(runtime, authorization)
        if clean_text(payload.user_id) not in {"", owner_uid}:
            raise HTTPException(
                status_code=403,
                detail="user_id_mismatch: userId must match the authenticated Firebase account.",
            )
        data["user_id"] = owner_uid
    await require_server_alerts(runtime, owner_uid)
    if payload.enabled:
        await _require_alert_room(runtime, owner_uid)
    _ensure_known_alert_sources(payload.sources, runtime.service.adapters)
    if runtime.rule_store is None:
        alert_id = runtime.repository.create_alert(alert_rule_row(data))
    else:
        alert_id = runtime.rule_store.new_id()
        row = alert_rule_row(data)
        try:
            await runtime.rule_store.save({**row, "id": alert_id})
        except RuleStoreError as exc:
            raise _rule_store_failed(exc) from exc
        runtime.repository.put_alert(alert_id, row)
    return alert_public(runtime.repository.get_alert(alert_id))


@router.get("/alerts")
async def list_alerts(
    request: Request,
    enabled: bool | None = None,
    limit: int = Query(default=50, ge=1, le=100),
    offset: int = Query(default=0, ge=0),
    authorization: str | None = Header(default=None),
) -> dict[str, Any]:
    runtime = request.app.state.runtime
    require_rules_ready(runtime)
    uid = await _alert_owner_uid(runtime, authorization)
    alerts, total = runtime.repository.list_alerts(
        limit=limit, offset=offset, enabled=enabled, user_id=uid
    )
    return {
        "alerts": [alert_public(alert) for alert in alerts],
        "total": total,
        "limit": limit,
        "offset": offset,
        "has_next": offset + len(alerts) < total,
    }


@router.get("/alerts/{alert_id}")
async def get_alert(
    alert_id: int,
    request: Request,
    authorization: str | None = Header(default=None),
) -> dict[str, Any]:
    runtime = request.app.state.runtime
    require_rules_ready(runtime)
    uid = await _alert_owner_uid(runtime, authorization)
    alert = runtime.repository.get_alert(alert_id)
    if alert is None:
        raise HTTPException(status_code=404, detail="alert not found")
    _ensure_alert_owner(alert, uid)
    return alert_public(alert)


@router.patch("/alerts/{alert_id}")
async def update_alert(
    alert_id: int,
    payload: AlertRuleUpdate,
    request: Request,
    authorization: str | None = Header(default=None),
) -> dict[str, Any]:
    runtime = request.app.state.runtime
    require_rules_ready(runtime)
    uid = await _alert_owner_uid(runtime, authorization)
    existing = runtime.repository.get_alert(alert_id)
    if existing is None:
        raise HTTPException(status_code=404, detail="alert not found")
    _ensure_alert_owner(existing, uid)
    existing_owner = clean_text(existing.get("user_id"))
    changes = payload.model_dump(exclude_unset=True)
    if "user_id" in changes and existing_owner and clean_text(changes.get("user_id")) != existing_owner:
        raise HTTPException(
            status_code=403,
            detail="owner_change_forbidden: une règle d'alerte ne peut pas changer de propriétaire.",
        )
    merged = {key: existing.get(key) for key in AlertRuleFields.model_fields}
    merged.update(changes)
    try:
        validated = AlertRuleCreate(**merged)
    except ValueError as exc:
        raise HTTPException(status_code=422, detail=str(exc)) from exc
    await require_server_alerts(runtime, validated.user_id)
    if validated.enabled and not existing.get("enabled"):
        await _require_alert_room(runtime, clean_text(validated.user_id), alert_id)
    _ensure_known_alert_sources(validated.sources, runtime.service.adapters)
    row = alert_rule_row(validated.model_dump())
    if runtime.rule_store is not None:
        try:
            await runtime.rule_store.save({**row, "id": alert_id, "created_at": existing.get("created_at")})
        except RuleStoreError as exc:
            raise _rule_store_failed(exc) from exc
    updated = runtime.repository.update_alert(alert_id, row)
    if updated is None:
        raise HTTPException(status_code=404, detail="alert not found")
    return alert_public(updated)


@router.delete("/alerts/{alert_id}", status_code=204)
async def delete_alert(
    alert_id: int,
    request: Request,
    authorization: str | None = Header(default=None),
) -> Response:
    runtime = request.app.state.runtime
    require_rules_ready(runtime)
    uid = await _alert_owner_uid(runtime, authorization)
    existing = runtime.repository.get_alert(alert_id)
    if existing is None:
        raise HTTPException(status_code=404, detail="alert not found")
    _ensure_alert_owner(existing, uid)
    # Suppression volontairement hors contrôle du plan : un propriétaire redescendu en
    # Gratuit doit pouvoir supprimer sa propre règle (l'envoi ignore déjà les règles downgrade).
    if runtime.rule_store is not None:
        try:
            await runtime.rule_store.delete(alert_id)
        except RuleStoreError as exc:
            raise _rule_store_failed(exc) from exc
    if not runtime.repository.delete_alert(alert_id):
        raise HTTPException(status_code=404, detail="alert not found")
    return Response(status_code=204)


@router.get("/alerts/{alert_id}/events")
async def alert_events(
    alert_id: int,
    request: Request,
    status: str | None = None,
    limit: int = Query(default=20, ge=1, le=100),
    offset: int = Query(default=0, ge=0),
    authorization: str | None = Header(default=None),
) -> dict[str, Any]:
    runtime = request.app.state.runtime
    require_rules_ready(runtime)
    uid = await _alert_owner_uid(runtime, authorization)
    alert = runtime.repository.get_alert(alert_id)
    if alert is None:
        raise HTTPException(status_code=404, detail="alert not found")
    _ensure_alert_owner(alert, uid)
    return _event_page(
        runtime.repository,
        alert_id=alert_id,
        status=clean_text(status) or None,
        limit=limit,
        offset=offset,
    )


@router.get("/alert-events")
async def all_alert_events(
    request: Request,
    alert_id: int | None = Query(default=None, ge=1),
    status: str | None = None,
    limit: int = Query(default=20, ge=1, le=100),
    offset: int = Query(default=0, ge=0),
    authorization: str | None = Header(default=None),
) -> dict[str, Any]:
    runtime = request.app.state.runtime
    require_rules_ready(runtime)
    uid = await _alert_owner_uid(runtime, authorization)
    return _event_page(
        runtime.repository,
        alert_id=alert_id,
        status=clean_text(status) or None,
        limit=limit,
        offset=offset,
        user_id=uid,
    )


@router.get("/stats")
def stats(request: Request) -> dict[str, Any]:
    runtime = request.app.state.runtime
    require_rules_ready(runtime)
    return {
        "stats": runtime.repository.stats(),
        "sources": runtime.service.source_health(),
    }
