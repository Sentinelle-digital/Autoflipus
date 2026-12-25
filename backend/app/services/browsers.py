"""Browsers that asked for the alerts of an account (web app)."""

from __future__ import annotations

import asyncio
import json
import logging
from dataclasses import asdict, dataclass
from typing import Any

from ..config import Settings
from .entitlements import EntitlementService

logger = logging.getLogger(__name__)

COLLECTION = "server_alert_browsers"
MAX_PER_ACCOUNT = 5


@dataclass(frozen=True)
class Browser:
    token: str
    language: str = "fr"


class AlertBrowsers:
    """Kept in memory, with a copy in a server-only Firestore collection for the next start."""

    def __init__(self, settings: Settings, entitlements: EntitlementService):
        self._entitlements = entitlements
        self._stored = settings.alert_rules_firestore_enabled
        self._accounts: dict[str, list[Browser]] = {}
        self._lock = asyncio.Lock()
        self.ready = not self._stored

    def of(self, uid: str) -> list[Browser]:
        return list(self._accounts.get(uid, ()))

    async def restore(self) -> None:
        accounts: dict[str, list[Browser]] = {}
        for uid, fields in await self._entitlements.list_documents(COLLECTION):
            try:
                accounts[uid] = [Browser(**item) for item in json.loads(fields["browsers"]["stringValue"])]
            except (KeyError, TypeError, ValueError):
                logger.warning("browsers_unreadable", extra={"event": "browsers_unreadable"})
        self._accounts = accounts
        self.ready = True

    async def add(self, uid: str, browser: Browser) -> None:
        async with self._lock:
            # One browser serves one account: the last person who turned the alerts on.
            for other in [key for key, known in self._accounts.items() if key != uid]:
                await self._drop(other, browser.token)
            known = self._accounts.get(uid, [])
            if browser in known:
                return
            others = [item for item in known if item.token != browser.token]
            await self._save(uid, [*others, browser][-MAX_PER_ACCOUNT:])

    async def remove(self, uid: str, token: str) -> None:
        async with self._lock:
            await self._drop(uid, token)

    async def forget(self, uid: str) -> None:
        async with self._lock:
            await self._save(uid, [])

    async def _drop(self, uid: str, token: str) -> None:
        known = self._accounts.get(uid, [])
        left = [item for item in known if item.token != token]
        if len(left) != len(known):
            await self._save(uid, left)

    async def _save(self, uid: str, browsers: list[Browser]) -> None:
        if self._stored:
            path = f"{COLLECTION}/{uid}"
            if browsers:
                value = json.dumps([asdict(item) for item in browsers])
                await self._entitlements.put_document(path, {"browsers": {"stringValue": value}})
            else:
                await self._entitlements.delete_document(path)
        if browsers:
            self._accounts[uid] = browsers
        else:
            self._accounts.pop(uid, None)
