from __future__ import annotations

import logging
import secrets
from typing import Any

from fastapi import APIRouter, Depends, Header, HTTPException, Query, Request

from ..core.normalize import clean_text
from ..models import ListingQuery, ListingSort, ScrapeRequest
from ..sources.registry import resolve_source_name
from .serializers import serialize_listing

logger = logging.getLogger(__name__)


def require_api_key(request: Request, x_api_key: str | None = Header(default=None)) -> None:
    """Require X-API-Key in production. Dev mode must be enabled explicitly."""
    settings = request.app.state.runtime.settings
    if settings.is_dev_mode:
        return
    expected = settings.api_key
    supplied = (x_api_key or "").strip()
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
        sort=sort,
        page=page,
        page_size=page_size,
    )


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


@router.post("/scrape")
async def run_scrape(payload: ScrapeRequest, request: Request) -> dict[str, Any]:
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


@router.get("/stats")
def stats(request: Request) -> dict[str, Any]:
    runtime = request.app.state.runtime
    return {
        "stats": runtime.repository.stats(),
        "sources": runtime.service.source_health(),
    }
