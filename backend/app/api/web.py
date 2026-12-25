"""Routes of the web app (app.flipus.be)."""

from __future__ import annotations

from typing import Any

from fastapi import APIRouter, Depends, Header, HTTPException, Query, Request

from ..core.normalize import clean_text
from .routes import authenticated_uid, require_api_key

# Same numbers as PlanCatalog.FREE in the Android app.
FREE_SEARCHES_PER_DAY = 5
FREE_RESULTS_PER_SEARCH = 10

router = APIRouter(prefix="/v1/web", dependencies=[Depends(require_api_key)])


def _matches(item: dict[str, Any], bounds: dict[str, float | None], fuel: str, gearbox: str) -> bool:
    for name, field in (("price", "price"), ("year", "year"), ("mileage", "mileageKm")):
        low, high = bounds[f"min_{name}"], bounds[f"max_{name}"]
        value = item[field]
        if (low is not None or high is not None) and not value:
            return False
        if low is not None and value < low or high is not None and value > high:
            return False
    return (not fuel or item["fuel"].lower() == fuel.lower()) and (
        not gearbox or item["gearbox"].lower() == gearbox.lower()
    )


@router.get("/search")
async def search(
    request: Request,
    q: str = Query(default="", max_length=120),
    country: str = Query(default="", pattern="^(BE|NL|FR|DE|ES|IT|AT|PT)?$"),
    market: str = Query(default="", pattern="^(BE|NL|LU|FR|DE|ES)?$"),
    min_price: float | None = Query(default=None, ge=0),
    max_price: float | None = Query(default=None, ge=0),
    min_year: int | None = Query(default=None, ge=1950, le=2039),
    max_year: int | None = Query(default=None, ge=1950, le=2039),
    max_mileage: int | None = Query(default=None, ge=0),
    fuel: str = Query(default="", max_length=40),
    gearbox: str = Query(default="", max_length=40),
    authorization: str | None = Header(default=None),
) -> dict[str, Any]:
    runtime = request.app.state.runtime
    uid = await authenticated_uid(runtime, authorization)
    if not runtime.web_limiter.allow(uid):
        raise HTTPException(status_code=429, detail="too_many_searches", headers={"Retry-After": "60"})
    service = runtime.web_search
    plan = await runtime.entitlements.plan_for(uid)
    left = None
    if plan == "FREE" and clean_text(q):
        left = service.searches_left(uid, f"{q} {country}", FREE_SEARCHES_PER_DAY)
        if left is None:
            raise HTTPException(status_code=403, detail="daily_searches_reached")
    answer = await service.search(q, country, market)
    bounds = {
        "min_price": min_price, "max_price": max_price, "min_year": min_year, "max_year": max_year,
        "min_mileage": None, "max_mileage": max_mileage,
    }
    items = [item for item in answer["items"] if _matches(item, bounds, clean_text(fuel), clean_text(gearbox))]
    total = len(items)
    return {
        "items": items[:FREE_RESULTS_PER_SEARCH] if plan == "FREE" else items,
        # Adverts of the resale country to compare with, never shown as results.
        "peers": [] if plan == "FREE" else answer["peers"],
        "total": total,
        "sources": answer["sources"],
        "plan": plan,
        "searches_left": left,
    }
