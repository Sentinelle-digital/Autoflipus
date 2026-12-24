from __future__ import annotations

import logging
from typing import Any

from fastapi import APIRouter, Depends, Header, HTTPException, Request, Response

from ..services.account_deletion import AccountDeletionError
from ..services.billing import BillingError
from ..services.entitlements import EntitlementStoreError
from ..services.rule_store import RuleStoreError
from ..services.trial import TrialError, TrialRefused
from .routes import authenticated_uid, require_api_key, require_rules_ready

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
