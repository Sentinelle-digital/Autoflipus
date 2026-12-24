from __future__ import annotations

import logging

from fastapi import APIRouter, Depends, Header, HTTPException, Request, Response

from ..services.account_deletion import AccountDeletionError
from ..services.billing import BillingError
from ..services.entitlements import EntitlementStoreError
from ..services.rule_store import RuleStoreError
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
