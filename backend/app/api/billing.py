from __future__ import annotations

import json
import logging
from typing import Any, Literal

from fastapi import APIRouter, Depends, Header, HTTPException, Request
from fastapi.responses import HTMLResponse
from pydantic import BaseModel

from ..services.billing import (
    AlreadySubscribed,
    BillingError,
    BillingNotConfigured,
    InvalidSignature,
    NoSubscription,
)
from ..services.entitlements import EntitlementStoreError
from ..services.trial import TrialError, TrialRefused
from .routes import authenticated_uid, require_api_key

logger = logging.getLogger(__name__)

MAX_WEBHOOK_BYTES = 1_000_000

router = APIRouter(prefix="/v1/billing", dependencies=[Depends(require_api_key)])
# Called by Stripe and by the customer's browser: neither has the app's key.
public_router = APIRouter()


class CheckoutRequest(BaseModel):
    product: Literal["pro_monthly", "credits_20", "credits_60"]


def _billing_failed(exc: Exception) -> HTTPException:
    if isinstance(exc, BillingNotConfigured):
        return HTTPException(status_code=503, detail="billing_not_configured")
    if isinstance(exc, AlreadySubscribed):
        return HTTPException(status_code=409, detail="already_subscribed")
    if isinstance(exc, NoSubscription):
        return HTTPException(status_code=404, detail="no_subscription")
    logger.warning("billing_failed", extra={"event": "billing_failed", "error": str(exc)[:200]})
    return HTTPException(status_code=502, detail="billing_unavailable")


@router.post("/checkout")
async def create_checkout(
    payload: CheckoutRequest,
    request: Request,
    authorization: str | None = Header(default=None),
) -> dict[str, Any]:
    runtime = request.app.state.runtime
    uid = await authenticated_uid(runtime, authorization)
    try:
        if payload.product.startswith("credits_") and not runtime.settings.stripe_credits_enabled:
            raise BillingNotConfigured("AI credits are not for sale")
        free_until, trial_key = None, ""
        if runtime.billing.open_for(uid) and payload.product == "pro_monthly":
            free_until, trial_key = await runtime.trial.before_first_payment(uid)
        page = await runtime.billing.create_checkout(uid, payload.product, free_until, trial_key)
    except TrialRefused as exc:
        raise HTTPException(status_code=403, detail=str(exc)) from exc
    except (BillingError, EntitlementStoreError, TrialError) as exc:
        raise _billing_failed(exc) from exc
    return {
        "url": page.url,
        "test_mode": not runtime.billing.live,
        "first_charge_at_ms": int(page.first_charge_at.timestamp() * 1000) if page.first_charge_at else None,
    }


@router.get("/status")
async def sales_status(request: Request, authorization: str | None = Header(default=None)) -> dict[str, bool]:
    """Can this account buy now, and has it reserved Pro?"""
    runtime = request.app.state.runtime
    uid = await authenticated_uid(runtime, authorization)
    try:
        return {"open": runtime.billing.open_for(uid), "reserved": await runtime.sales.is_reserved(uid)}
    except EntitlementStoreError as exc:
        raise _billing_failed(exc) from exc


@router.post("/reservation")
async def reserve_pro(request: Request, authorization: str | None = Header(default=None)) -> dict[str, bool]:
    """Remember that this account wants Pro. No card, nothing is charged. Safe to call again."""
    runtime = request.app.state.runtime
    uid = await authenticated_uid(runtime, authorization)
    try:
        await runtime.sales.reserve(uid)
    except EntitlementStoreError as exc:
        raise _billing_failed(exc) from exc
    return {"reserved": True}


@router.post("/portal")
async def create_portal(request: Request, authorization: str | None = Header(default=None)) -> dict[str, Any]:
    runtime = request.app.state.runtime
    uid = await authenticated_uid(runtime, authorization)
    try:
        url = await runtime.billing.create_portal(uid)
    except (BillingError, EntitlementStoreError) as exc:
        raise _billing_failed(exc) from exc
    return {"url": url, "test_mode": not runtime.billing.live}


@router.post("/credits/consume")
async def consume_credit(request: Request, authorization: str | None = Header(default=None)) -> dict[str, int]:
    """Called by the app after an AI analysis made beyond the free daily limit."""
    runtime = request.app.state.runtime
    uid = await authenticated_uid(runtime, authorization)
    try:
        remaining = await runtime.entitlements.consume_credit(uid)
    except EntitlementStoreError as exc:
        raise _billing_failed(exc) from exc
    if remaining is None:
        raise HTTPException(status_code=409, detail="no_credits")
    return {"remaining": remaining}


@public_router.post("/stripe/webhook")
async def stripe_webhook(
    request: Request, stripe_signature: str | None = Header(default=None)
) -> dict[str, bool]:
    billing = request.app.state.runtime.billing
    payload = b""
    async for chunk in request.stream():
        payload += chunk
        if len(payload) > MAX_WEBHOOK_BYTES:
            raise HTTPException(status_code=413, detail="payload_too_large")
    try:
        billing.check_signature(payload, stripe_signature or "")
        event = json.loads(payload)
        if not isinstance(event, dict):
            raise ValueError("not an object")
        # Any failure below answers 5xx: Stripe sends the event again later.
        return {"updated": await billing.handle_event(event)}
    except InvalidSignature as exc:
        raise HTTPException(status_code=400, detail="invalid_signature") from exc
    except ValueError as exc:
        raise HTTPException(status_code=400, detail="invalid_payload") from exc
    except (BillingError, EntitlementStoreError) as exc:
        raise _billing_failed(exc) from exc


_PAGES = {
    "merci": ("Paiement reçu, merci !", "Ton achat s'active en quelques secondes. Reviens dans l'appli Flipus."),
    "annule": ("Paiement annulé", "Rien ne t'a été facturé. Tu peux revenir dans l'appli Flipus."),
    "retour": ("C'est noté", "Tu peux revenir dans l'appli Flipus."),
}


@public_router.get("/paiement/{page}", response_class=HTMLResponse)
def payment_page(page: Literal["merci", "annule", "retour"]) -> str:
    title, text = _PAGES[page]
    return (
        '<!doctype html><html lang="fr"><head><meta charset="utf-8">'
        '<meta name="viewport" content="width=device-width,initial-scale=1"><meta name="robots" content="noindex">'
        f"<title>{title} · Flipus</title><style>body{{margin:0;min-height:100vh;display:grid;place-items:center;"
        "background:#0b0d10;color:#f4f4f5;font:18px/1.5 system-ui,sans-serif;text-align:center}"
        "main{max-width:26rem;padding:2rem}h1{font-size:1.7rem;color:#ff7a1a}</style></head>"
        f"<body><main><h1>{title}</h1><p>{text}</p></main></body></html>"
    )
