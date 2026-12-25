from __future__ import annotations

import logging
from typing import Any

from fastapi import APIRouter, Depends, Header, HTTPException, Request, Response

from ..models import AlertBrowser, FollowedList
from ..services.account_deletion import AccountDeletionError
from ..services.alerts import AlertDeliveryError
from ..services.billing import BillingError
from ..services.browsers import Browser
from ..services.entitlements import EntitlementStoreError
from ..services.rule_store import RuleStoreError
from ..services.trial import TrialError, TrialRefused
from .routes import require_server_alerts, authenticated_uid, require_api_key, require_rules_ready

logger = logging.getLogger(__name__)

router = APIRouter(prefix="/v1/account", dependencies=[Depends(require_api_key)])


@router.delete("", status_code=204)
async def delete_account(request: Request, authorization: str | None = Header(default=None)) -> Response:
    """Erase the signed-in account. Safe to call again after an error: it goes on where it stopped."""
    runtime = request.app.state.runtime
    uid = await authenticated_uid(runtime, authorization)
    require_rules_ready(runtime)
    try:
        await runtime.account_deletion.delete(uid)
    except (AccountDeletionError, BillingError, EntitlementStoreError, RuleStoreError) as exc:
        logger.warning(
            "account_deletion_failed", extra={"event": "account_deletion_failed", "error": str(exc)[:200]}
        )
        raise HTTPException(status_code=503, detail="account_deletion_failed") from exc
    return Response(status_code=204)


@router.post("/sign-out-everywhere", status_code=204)
async def sign_out_everywhere(request: Request, authorization: str | None = Header(default=None)) -> Response:
    """Close every session of the signed-in account, this one included."""
    runtime = request.app.state.runtime
    uid = await authenticated_uid(runtime, authorization)
    try:
        await runtime.account_deletion.sign_out_everywhere(uid)
        await runtime.browsers.forget(uid)
    except (AccountDeletionError, EntitlementStoreError) as exc:
        logger.warning("sign_out_failed", extra={"event": "sign_out_failed", "error": str(exc)[:200]})
        raise HTTPException(status_code=503, detail="sign_out_failed") from exc
    return Response(status_code=204)


@router.post("/trial")
async def start_trial(request: Request, authorization: str | None = Header(default=None)) -> dict[str, Any]:
    """Give the free Pro days, or the end date they already have. Safe to call again."""
    runtime = request.app.state.runtime
    uid = await authenticated_uid(runtime, authorization)
    try:
        trial = await runtime.trial.start(uid)
    except TrialRefused as exc:
        raise HTTPException(status_code=403, detail=str(exc)) from exc
    except (TrialError, EntitlementStoreError) as exc:
        logger.warning("trial_failed", extra={"event": "trial_failed", "error": str(exc)[:200]})
        raise HTTPException(status_code=503, detail="trial_unavailable") from exc
    if trial is None:
        return {"trial_ends_at_ms": None, "open_ended": False}
    return {"trial_ends_at_ms": int(trial.ends_at.timestamp() * 1000), "open_ended": trial.open_ended}


BROWSER_TEST = {
    "fr": {"title": "Flipus", "body": "Tes alertes arrivent bien sur cet appareil."},
    "nl": {"title": "Flipus", "body": "Je meldingen komen goed aan op dit toestel."},
}


async def _browser_account(request: Request, authorization: str | None) -> tuple[Any, str]:
    runtime = request.app.state.runtime
    uid = await authenticated_uid(runtime, authorization)
    if not runtime.browsers.ready:
        raise HTTPException(status_code=503, detail="alert_rules_loading", headers={"Retry-After": "10"})
    return runtime, uid


def _browsers_failed(exc: EntitlementStoreError) -> HTTPException:
    logger.warning("browsers_not_saved", extra={"event": "browsers_not_saved", "error": str(exc)[:200]})
    return HTTPException(status_code=503, detail="browsers_unavailable")


@router.put("/browsers", status_code=204)
async def add_browser(
    payload: AlertBrowser, request: Request, authorization: str | None = Header(default=None)
) -> Response:
    """Show the alerts of this account in this browser too. Safe to call again."""
    runtime, uid = await _browser_account(request, authorization)
    await require_server_alerts(runtime, uid)
    try:
        await runtime.browsers.add(uid, Browser(payload.token, payload.language))
    except EntitlementStoreError as exc:
        raise _browsers_failed(exc) from exc
    return Response(status_code=204)


@router.post("/browsers/remove", status_code=204)
async def remove_browser(
    payload: AlertBrowser, request: Request, authorization: str | None = Header(default=None)
) -> Response:
    """Works on every plan: turning the alerts off never needs Pro."""
    runtime, uid = await _browser_account(request, authorization)
    try:
        await runtime.browsers.remove(uid, payload.token)
    except EntitlementStoreError as exc:
        raise _browsers_failed(exc) from exc
    return Response(status_code=204)


@router.post("/browsers/test", status_code=204)
async def test_browser(
    payload: AlertBrowser, request: Request, authorization: str | None = Header(default=None)
) -> Response:
    runtime, uid = await _browser_account(request, authorization)
    if not runtime.web_limiter.allow(uid):
        raise HTTPException(status_code=429, detail="too_many_searches", headers={"Retry-After": "60"})
    browser = next((item for item in runtime.browsers.of(uid) if item.token == payload.token), None)
    if browser is None:
        raise HTTPException(status_code=404, detail="browser_unknown")
    try:
        await runtime.alerts.notifier.send_fcm(
            browser.token, {"browser": True, "notice": BROWSER_TEST[browser.language]}
        )
    except AlertDeliveryError as exc:
        logger.warning("browser_push_failed", extra={"event": "browser_push_failed", "error": str(exc)[:100]})
        raise HTTPException(status_code=502, detail="push_failed") from exc
    return Response(status_code=204)


@router.put("/followed")
async def follow_adverts(
    payload: FollowedList, request: Request, authorization: str | None = Header(default=None)
) -> dict[str, Any]:
    """Watch the price of these adverts. An empty list stops the watch, on every plan."""
    runtime = request.app.state.runtime
    uid = await authenticated_uid(runtime, authorization)
    if payload.adverts:
        await require_server_alerts(runtime, uid)
    if not runtime.followed.ready:
        raise HTTPException(status_code=503, detail="followed_loading", headers={"Retry-After": "10"})
    try:
        return {"adverts": await runtime.followed.replace(uid, payload)}
    except EntitlementStoreError as exc:
        logger.warning("followed_not_saved", extra={"event": "followed_not_saved", "error": str(exc)[:200]})
        raise HTTPException(status_code=503, detail="followed_unavailable") from exc
