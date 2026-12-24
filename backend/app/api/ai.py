from __future__ import annotations

import logging
from typing import Any, Literal

from fastapi import APIRouter, Depends, Header, HTTPException, Request
from pydantic import ValidationError

from ..services.ai import AiRefused, AiUnavailable
from ..services.ai_tasks import TASKS
from ..services.entitlements import EntitlementStoreError
from .routes import authenticated_uid, require_api_key

logger = logging.getLogger(__name__)

MAX_BODY_BYTES = 3_100_000

router = APIRouter(prefix="/v1/ai", dependencies=[Depends(require_api_key)])


@router.post("/{kind}")
async def run_analysis(
    kind: Literal["listing", "screenshot", "negotiation", "audit"],
    request: Request,
    authorization: str | None = Header(default=None),
) -> dict[str, Any]:
    """Run one AI analysis and count it. 403 or 429: not allowed now. 503: nothing was counted."""
    runtime = request.app.state.runtime
    uid = await authenticated_uid(runtime, authorization)
    if not runtime.ai_limiter.allow(uid):
        raise HTTPException(status_code=429, detail="too_fast", headers={"Retry-After": "60"})
    body = bytearray()
    async for chunk in request.stream():
        body += chunk
        if len(body) > MAX_BODY_BYTES:
            raise HTTPException(status_code=413, detail="payload_too_large")
    try:
        payload = TASKS[kind].payload.model_validate_json(bytes(body))
    except ValidationError as exc:
        raise HTTPException(status_code=422, detail="invalid_payload") from exc
    try:
        return {"result": await runtime.ai.run(uid, kind, payload)}
    except AiRefused as exc:
        status = 403 if str(exc) == "plan_upgrade_required" else 429
        raise HTTPException(status_code=status, detail=str(exc)) from exc
    except AiUnavailable as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc
    except EntitlementStoreError as exc:
        logger.warning("ai_count_failed", extra={"event": "ai_count_failed", "error": str(exc)[:200]})
        raise HTTPException(status_code=503, detail="ai_failed") from exc
