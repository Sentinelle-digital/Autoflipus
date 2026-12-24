from __future__ import annotations

import asyncio
import json
import logging
import time
import uuid
from collections import Counter
from collections.abc import Callable
from dataclasses import dataclass
from datetime import datetime, timezone
from typing import Any

import httpx
from pydantic import BaseModel

from ..config import Settings
from ..core.firebase import SCOPE_CLOUD_PLATFORM, FirebaseTokenProvider
from .ai_tasks import PRIMARY_MODEL, TASKS, Attempt, Task
from .entitlements import PRO_PLANS, EntitlementService, EntitlementStoreError, effective_plan

logger = logging.getLogger(__name__)

GEMINI_API = "https://generativelanguage.googleapis.com/v1beta"
# Dollars per million tokens (input, output), which is also millionths of a dollar per token.
PRICES = {"gemini-4-hydrogen": (1.5, 7.5), "gemini-3.5-flash-lite": (0.3, 2.5)}
# Set aside while a call runs, and kept when Google never said what it cost.
EXPECTED_MICROS = 20_000
MAX_REFUNDS_PER_DAY = 5


class AiRefused(RuntimeError):
    """The account may not run this analysis now. ``str(exc)`` is the code sent to the app."""


class AiUnavailable(RuntimeError):
    """No analysis was made. ``str(exc)`` is the code sent to the app."""


@dataclass
class _Answer:
    result: dict[str, Any] | None = None
    micros: int = 0
    error: str = "ai_failed"


class AiService:
    """Runs the app's AI analyses and counts them where a modified app cannot reach.

    Every analysis is paid for before Google is called: on the daily allowance first, then on a
    bought credit. It is given back when Google fails. Pro accounts never use a credit.
    """

    def __init__(
        self,
        settings: Settings,
        entitlements: EntitlementService,
        *,
        client: httpx.AsyncClient | None = None,
        token_provider: Any = None,
        api: str = GEMINI_API,
        clock: Callable[[], float] = time.time,
    ):
        self._settings = settings
        self._entitlements = entitlements
        self._client = client or httpx.AsyncClient(timeout=20.0)
        self._owns_client = client is None
        self._key = settings.gemini_api_key.get_secret_value()
        has_account = bool(settings.firebase_credentials_json_value or settings.firebase_credentials_file)
        self._provider = token_provider or (
            FirebaseTokenProvider(
                scope=SCOPE_CLOUD_PLATFORM,
                credentials_file=settings.firebase_credentials_file,
                credentials_json=settings.firebase_credentials_json_value,
                project_id=settings.firebase_project_id,
            )
            if has_account
            else None
        )
        self._api = api
        self._clock = clock
        self.state = "loading" if settings.ai_enabled and (self._key or self._provider) else "off"
        self._day = ""
        self._free_micros: int | None = None
        self._audits: Counter[str] = Counter()
        self._refunds: Counter[str] = Counter()
        self._running: set[asyncio.Task] = set()
        self._budget_lock = asyncio.Lock()

    async def check(self) -> None:
        """Find out whether Google accepts this server, with a call that is free of charge."""
        delay = 5.0
        while self.state == "loading":
            body = {"contents": [{"role": "user", "parts": [{"text": "ok"}]}]}
            try:
                response = await self._post(PRIMARY_MODEL, "countTokens", body, 15.0)
                status = response.status_code
            except (httpx.HTTPError, AiUnavailable) as exc:
                status = 0
                logger.warning("ai_check_failed", extra={"event": "ai_check_failed", "error": type(exc).__name__})
            if status == 200:
                self.state = "ready"
            elif 400 <= status < 500 and status != 429:
                self._refuse(status)
            else:
                await asyncio.sleep(delay)
                delay = min(delay * 2, 300.0)

    def _refuse(self, status: int) -> None:
        self.state = "refused"
        logger.warning("ai_access_refused", extra={"event": "ai_access_refused", "status": status})

    async def run(self, uid: str, kind: str, payload: BaseModel) -> dict[str, Any]:
        # The person may close the app meanwhile: finish anyway, so that a failure is given back.
        running = asyncio.create_task(self._run(uid, TASKS[kind], payload))
        self._running.add(running)
        running.add_done_callback(self._finished)
        return await asyncio.shield(running)

    def _finished(self, task: asyncio.Task) -> None:
        self._running.discard(task)
        if not task.cancelled():
            task.exception()

    async def _run(self, uid: str, task: Task, payload: BaseModel) -> dict[str, Any]:
        if self.state in {"off", "refused"}:
            raise AiUnavailable("ai_not_configured")
        # Read straight from Firestore: a cached or failed read could charge a Pro account.
        plan = effective_plan(
            await self._entitlements.read_fields(uid), self._clock(), self._entitlements.trials_run_until
        )
        pro = plan in PRO_PLANS
        if task.pro_only and not pro:
            raise AiRefused("plan_upgrade_required")
        day = self._today()
        with_credit = False
        if task.counted:
            limit = self._settings.ai_pro_daily_limit if pro else self._settings.ai_free_daily_limit
            if not await self._entitlements.count_ai_use(uid, day, limit, negotiation=task.pro_only):
                if pro:
                    raise AiRefused("fair_use_limit")
                if await self._entitlements.consume_credit(uid) is None:
                    raise AiRefused("daily_limit")
                with_credit = True
        else:
            limit = self._settings.ai_pro_daily_audits if pro else self._settings.ai_free_daily_audits
            if self._audits[uid] >= limit:
                raise AiRefused("daily_limit")
            self._audits[uid] += 1

        free = not pro and not with_credit
        try:
            if free:
                await self._hold_free_budget(day)
            answer = await self._ask(task, payload)
            if free:
                await self._settle_free_budget(day, answer.micros)
        except (AiRefused, EntitlementStoreError):
            await self._give_back(uid, task, day, with_credit)
            raise
        if answer.result is not None:
            return answer.result
        if self._refunds[uid] < MAX_REFUNDS_PER_DAY:
            self._refunds[uid] += 1
            await self._give_back(uid, task, day, with_credit)
        raise AiUnavailable(answer.error)

    def _today(self) -> str:
        """Same UTC day as the app's counters. The counters kept in memory start again with it."""
        day = datetime.fromtimestamp(self._clock(), timezone.utc).strftime("%Y-%m-%d")
        if day != self._day:
            self._day = day
            self._free_micros = None
            self._audits.clear()
            self._refunds.clear()
        return day

    async def _hold_free_budget(self, day: str) -> None:
        async with self._budget_lock:
            if self._free_micros is None:
                self._free_micros = await self._entitlements.read_free_ai_spending(day)
            if self._free_micros >= self._settings.ai_free_daily_budget_usd * 1_000_000:
                raise AiRefused("free_budget_used")
            self._free_micros += EXPECTED_MICROS

    async def _settle_free_budget(self, day: str, micros: int) -> None:
        if day == self._day and self._free_micros is not None:
            self._free_micros += micros - EXPECTED_MICROS
        if micros:
            try:
                await self._entitlements.add_free_ai_spending(day, micros)
            except EntitlementStoreError as exc:
                # The total in memory still counts it until the server restarts.
                logger.warning("ai_spending_not_saved", extra={"event": "ai_spending_not_saved", "error": str(exc)[:200]})

    async def _give_back(self, uid: str, task: Task, day: str, with_credit: bool) -> None:
        if not task.counted:
            return
        try:
            if with_credit:
                await self._entitlements.refund_credit(uid, uuid.uuid4().hex)
            else:
                await self._entitlements.uncount_ai_use(uid, day, negotiation=task.pro_only)
        except EntitlementStoreError as exc:
            logger.error("ai_refund_failed", extra={"event": "ai_refund_failed", "error": str(exc)[:200]})

    async def _ask(self, task: Task, payload: BaseModel) -> _Answer:
        parts = task.parts(payload)
        micros = 0
        for attempt in task.attempts:
            try:
                response = await self._post(attempt.model, "generateContent", _body(task, attempt, parts), attempt.timeout)
            except httpx.TimeoutException:
                micros += EXPECTED_MICROS
                self._log_failure(task, attempt, "timeout")
                continue
            except (httpx.HTTPError, AiUnavailable) as exc:
                self._log_failure(task, attempt, type(exc).__name__)
                continue
            if response.status_code in {401, 403}:
                self._refuse(response.status_code)
                return _Answer(micros=micros, error="ai_not_configured")
            if response.status_code != 200:
                self._log_failure(task, attempt, f"HTTP {response.status_code}")
                continue
            result, cost = _read_answer(response, attempt.model)
            micros += cost
            if result is not None:
                return _Answer(result, micros)
            self._log_failure(task, attempt, "unreadable answer")
        return _Answer(micros=micros)

    @staticmethod
    def _log_failure(task: Task, attempt: Attempt, error: str) -> None:
        logger.warning(
            "ai_call_failed",
            extra={"event": "ai_call_failed", "task": task.name, "model": attempt.model, "error": error},
        )

    async def _post(self, model: str, action: str, body: dict[str, Any], timeout: float) -> httpx.Response:
        if self._key:
            headers = {"x-goog-api-key": self._key}
        else:
            try:
                headers = {"Authorization": f"Bearer {await self._provider.get_access_token()}"}
            except Exception as exc:
                raise AiUnavailable("ai_failed") from exc
        return await self._client.post(
            f"{self._api}/models/{model}:{action}", headers=headers, json=body, timeout=timeout
        )

    async def aclose(self) -> None:
        if self._running:
            await asyncio.wait(self._running, timeout=5.0)
        if self._owns_client:
            await self._client.aclose()


def _body(task: Task, attempt: Attempt, parts: list[dict[str, Any]]) -> dict[str, Any]:
    return {
        "systemInstruction": {"parts": [{"text": task.instruction}]},
        "contents": [{"role": "user", "parts": parts}],
        "generationConfig": {
            "responseMimeType": "application/json",
            "responseSchema": task.schema,
            "maxOutputTokens": task.max_tokens,
            "thinkingConfig": {"thinkingLevel": attempt.thinking},
        },
    }


def _read_answer(response: httpx.Response, model: str) -> tuple[dict[str, Any] | None, int]:
    """The JSON object written by the model, if any, and what the call cost."""
    try:
        payload = response.json()
        usage = payload.get("usageMetadata") or {}
        price_in, price_out = PRICES[model]
        written = usage.get("candidatesTokenCount", 0) + usage.get("thoughtsTokenCount", 0)
        cost = round(usage.get("promptTokenCount", 0) * price_in + written * price_out)
    except (ValueError, AttributeError, TypeError):
        return None, EXPECTED_MICROS
    try:
        parts = payload["candidates"][0]["content"]["parts"]
        result = json.loads("".join(part.get("text", "") for part in parts if not part.get("thought")))
    except (KeyError, IndexError, TypeError, ValueError, AttributeError):
        return None, cost
    return (result if isinstance(result, dict) else None), cost
