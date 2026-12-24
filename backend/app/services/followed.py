"""Watch the price of the adverts people follow, and tell their phone when it drops.

The phone sends its list. The list and the last known prices live in one server-only Firestore
document per account, because the disk of the server is wiped at each deployment.
"""

from __future__ import annotations

import asyncio
import json
import logging
import re
import time
from collections.abc import Callable
from dataclasses import dataclass
from typing import Any
from urllib.parse import urlsplit

from ..config import Settings
from ..core.errors import FetchBlocked, FetchFailed, RobotsDisallowed, SourcePaused
from ..core.normalize import clean_text
from ..models import FollowedList
from .alerts import AlertDeliveryError
from .entitlements import EntitlementService

logger = logging.getLogger(__name__)

COLLECTION = "server_followed_adverts"
MIN_INTERVAL_SECONDS = 7.0
# The same sites give the new adverts of the alerts: keep them a light load, one page at a time.
SITE_PAUSE_SECONDS = 30.0
REMOVAL_CONFIRM_SECONDS = 1800.0
BLOCKED_PAUSE_SECONDS = 3600.0
MAX_BLOCKED_PAUSE_SECONDS = 86_400.0
RECENT_CHECK_SECONDS = 86_400.0
TICK_SECONDS = 5.0

# Host without "www.": source name and country. No other address is ever opened.
SITES = {
    "2ememain.be": ("2ememain", "BE"),
    "2dehands.be": ("2dehands", "BE"),
    "marktplaats.nl": ("marktplaats", "NL"),
    "vroom.be": ("vroom", "BE"),
    "viabovag.nl": ("viabovag", "NL"),
    "autotrack.nl": ("autotrack", "NL"),
}

WORDS = {
    "fr": {
        "drop": "Baisse de prix sur une annonce suivie",
        "removed": "Annonce suivie retirée",
        "removed_body": "vendue ou supprimée. Appelle le vendeur avant de te déplacer.",
        "advert": "Annonce",
    },
    "nl": {
        "drop": "Prijsdaling op een gevolgde advertentie",
        "removed": "Gevolgde advertentie verwijderd",
        "removed_body": "verkocht of verwijderd. Bel de verkoper voor je vertrekt.",
        "advert": "Advertentie",
    },
}

_LD_JSON = re.compile(r"<script[^>]+application/ld\+json[^>]*>(.*?)</script>", re.IGNORECASE | re.DOTALL)
_JSON_PRICE = re.compile(r'"price"\s*:\s*"?([0-9][0-9 .,\u00A0\u202F]*)')
_META_PRICES = (
    re.compile(
        r"""<meta[^>]+(?:property|name)=["'](?:product:price:amount|og:price:amount)["'][^>]+content=["']([^"']+)["']""",
        re.IGNORECASE,
    ),
    re.compile(
        r"""<meta[^>]+content=["']([^"']+)["'][^>]+(?:property|name)=["'](?:product:price:amount|og:price:amount)["']""",
        re.IGNORECASE,
    ),
    re.compile(r"""itemprop=["']price["'][^>]*content=["']([^"']+)["']""", re.IGNORECASE),
)


def site_of(url: str) -> tuple[str, str] | None:
    """Source and country of an advert the server may open, None for any other address."""
    try:
        parts = urlsplit(url)
        port = parts.port
    except ValueError:
        return None
    if parts.scheme != "https" or port not in (None, 443) or parts.username or parts.password:
        return None
    if len(parts.path) < 2:
        return None
    return SITES.get((parts.hostname or "").removeprefix("www."))


def _parse_price(raw: str) -> float | None:
    """Same reading as FollowedListingEngine.parsePrice in the app: "12.500" is 12500."""
    cleaned = re.sub(r"[\s\u00A0\u202F€]", "", raw).rstrip(".,")
    if not cleaned:
        return None
    if re.fullmatch(r"\d+[.,]\d{1,2}", cleaned):
        text = cleaned.replace(",", ".")
    else:
        text = cleaned.replace(".", "").replace(",", "")
    try:
        value = float(text)
    except ValueError:
        return None
    return value if 300 <= value <= 2_000_000 else None


def advert_price(html: str) -> float | None:
    """Asking price written in the structured data of an advert page."""
    blocks = _LD_JSON.findall(html)
    for pattern, texts in ((_JSON_PRICE, blocks), *((meta, (html,)) for meta in _META_PRICES)):
        for text in texts:
            for raw in pattern.findall(text):
                price = _parse_price(raw)
                if price is not None:
                    return price
    return None


@dataclass
class _Advert:
    url: str
    title: str
    price: float
    removed: bool = False


@dataclass
class _Account:
    token: str
    language: str
    adverts: dict[str, _Advert]


@dataclass
class _Site:
    next_at: float = 0.0
    blocks: int = 0


@dataclass
class _Check:
    """What the server knows about one page, whoever follows it. Lost at a restart, on purpose."""

    next_at: float = 0.0
    read_at: float = 0.0
    missing: bool = False


def _euros(value: float) -> str:
    return f"{value:,.0f}".replace(",", " ") + " €"


class FollowedAdverts:
    def __init__(
        self,
        settings: Settings,
        entitlements: EntitlementService,
        fetcher: Any,
        notifier: Any,
        *,
        clock: Callable[[], float] = time.time,
    ):
        self._entitlements = entitlements
        self._fetcher = fetcher
        self._notifier = notifier
        self._clock = clock
        self._interval = settings.followed_check_minutes * 60.0
        self._stored = settings.alert_rules_firestore_enabled
        self._accounts: dict[str, _Account] = {}
        self._checks: dict[str, _Check] = {}
        self._sites: dict[str, _Site] = {}
        self._locks: dict[str, asyncio.Lock] = {}
        self.ready = not self._stored

    @property
    def count(self) -> int:
        return len({url for account in self._accounts.values() for url in account.adverts})

    async def restore(self) -> None:
        accounts: dict[str, _Account] = {}
        for uid, fields in await self._entitlements.list_documents(COLLECTION):
            try:
                data = json.loads(fields["followed"]["stringValue"])
                adverts = {item["url"]: _Advert(**item) for item in data["adverts"]}
                accounts[uid] = _Account(data["token"], data["language"], adverts)
            except (KeyError, TypeError, ValueError):
                logger.warning("followed_unreadable", extra={"event": "followed_unreadable"})
        self._accounts = accounts
        self.ready = True

    async def replace(self, uid: str, wanted: FollowedList) -> list[dict[str, Any]]:
        """Take the phone's list. An advert already followed keeps what the server knows."""
        async with self._lock(uid):
            old = self._accounts.get(uid)
            adverts: dict[str, _Advert] = {}
            for item in wanted.adverts:
                if site_of(item.url) is None:
                    continue
                known = old.adverts.get(item.url) if old else None
                # The lowest of both: the phone may have announced a drop before the server saw it.
                prices = [price for price in (item.price, known.price if known else 0) if price > 0]
                adverts[item.url] = _Advert(
                    item.url, clean_text(item.title)[:120], min(prices, default=0), bool(known and known.removed)
                )
            account = _Account(wanted.fcm_token, wanted.language, adverts) if adverts else None
            if account != old:
                await self._save(uid, account)
            if account is None:
                self._accounts.pop(uid, None)
            else:
                self._accounts[uid] = account
        self._forget_unused()
        now = self._clock()
        return [
            {
                "url": advert.url,
                "price": advert.price,
                # True when the phone can leave this advert to the server.
                "watched": now - self._check(advert.url).read_at < RECENT_CHECK_SECONDS,
            }
            for advert in adverts.values()
        ]

    async def forget(self, uid: str) -> None:
        """The account is being deleted."""
        async with self._lock(uid):
            self._accounts.pop(uid, None)
            if self._stored:
                await self._entitlements.delete_document(f"{COLLECTION}/{uid}")
        self._locks.pop(uid, None)
        self._forget_unused()

    async def run(self) -> None:
        delay = TICK_SECONDS
        while True:
            try:
                if self.ready:
                    await self.check_due()
                else:
                    await self.restore()
                delay = TICK_SECONDS
            except Exception as exc:  # keep the watch alive
                logger.warning("followed_failed", extra={"event": "followed_failed", "error": str(exc)[:200]})
                delay = min(delay * 2, 300.0)
            await asyncio.sleep(delay)

    async def check_due(self) -> int:
        """Open at most one due page per site."""
        now = self._clock()
        due: dict[str, str] = {}
        for url in {url for account in self._accounts.values() for url in account.adverts}:
            source = site_of(url)[0]
            if self._sites.setdefault(source, _Site()).next_at > now or self._check(url).next_at > now:
                continue
            if source not in due or self._check(url).next_at < self._check(due[source]).next_at:
                due[source] = url
        await asyncio.gather(*(self._open(url) for url in due.values()))
        return len(due)

    async def _open(self, url: str) -> None:
        source, country = site_of(url)
        site = self._sites[source]
        check = self._check(url)
        now = self._clock()
        followers = [
            uid
            for uid, account in list(self._accounts.items())
            if url in account.adverts and await self._entitlements.can_use_server_alerts(uid)
        ]
        check.next_at = now + self._interval
        if not followers:
            return
        site.next_at = now + SITE_PAUSE_SECONDS
        price: float | None = None
        try:
            html = await self._fetcher.fetch(
                url, source=source, country=country, min_interval_seconds=MIN_INTERVAL_SECONDS
            )
            price = advert_price(html)
        except SourcePaused:
            check.next_at = now + REMOVAL_CONFIRM_SECONDS
            return
        except (FetchBlocked, RobotsDisallowed) as exc:
            # Not counted in the soft mode: a refused advert page must not stop the alerts.
            site.blocks += 1
            pause = min(BLOCKED_PAUSE_SECONDS * 2 ** (site.blocks - 1), MAX_BLOCKED_PAUSE_SECONDS)
            site.next_at = now + pause
            logger.warning(
                "followed_blocked", extra={"event": "followed_blocked", "source": source, "error": type(exc).__name__}
            )
            return
        except FetchFailed as exc:
            if exc.reason not in {"HTTP 404", "HTTP 410"}:
                return
            site.blocks = 0
            check.read_at = now
            if not check.missing:  # Asked twice: a site in trouble also answers 404.
                check.missing = True
                check.next_at = now + REMOVAL_CONFIRM_SECONDS
                return
        else:
            site.blocks = 0
            check.missing = False
            if price is None:
                return
            check.read_at = now
        for uid in followers:
            await self._update(uid, url, price)

    async def _update(self, uid: str, url: str, price: float | None) -> None:
        """Tell one account what changed. ``price`` is None for an advert that is gone."""
        async with self._lock(uid):
            account = self._accounts.get(uid)
            advert = account.adverts.get(url) if account else None
            if advert is None:
                return
            words = WORDS.get(account.language, WORDS["fr"])
            name = advert.title or words["advert"]
            old = advert.price
            notice = None
            if price is None:
                if advert.removed:
                    return
                notice = {"title": words["removed"], "body": f"{name} : {words['removed_body']}"}
            elif price < old - 1:
                change = f"{_euros(old)} → {_euros(price)} (−{_euros(old - price)})"
                notice = {"title": words["drop"], "body": f"{name} : {change}"}
            elif price == old and not advert.removed:
                return
            if notice and account.token:
                try:
                    await self._notifier.send_fcm(account.token, {"notice": {**notice, "url": url}})
                except AlertDeliveryError as exc:
                    logger.warning(
                        "followed_push_failed", extra={"event": "followed_push_failed", "error": str(exc)[:100]}
                    )
                    if str(exc) not in {"FCM HTTP 400", "FCM HTTP 404"}:
                        # The old price stays, so the next check tells the phone.
                        self._check(url).next_at = self._clock() + REMOVAL_CONFIRM_SECONDS
                        return
            advert.price = old if price is None else price
            advert.removed = price is None
            try:
                await self._save(uid, account)
            except Exception as exc:  # Kept in memory: at worst one repeated push after a restart.
                logger.warning("followed_not_saved", extra={"event": "followed_not_saved", "error": str(exc)[:200]})

    async def _save(self, uid: str, account: _Account | None) -> None:
        if not self._stored:
            return
        path = f"{COLLECTION}/{uid}"
        if account is None:
            await self._entitlements.delete_document(path)
            return
        data = {
            "token": account.token,
            "language": account.language,
            "adverts": [vars(advert) for advert in account.adverts.values()],
        }
        await self._entitlements.put_document(path, {"followed": {"stringValue": json.dumps(data, ensure_ascii=False)}})

    def _lock(self, uid: str) -> asyncio.Lock:
        return self._locks.setdefault(uid, asyncio.Lock())

    def _check(self, url: str) -> _Check:
        return self._checks.setdefault(url, _Check())

    def _forget_unused(self) -> None:
        used = {url for account in self._accounts.values() for url in account.adverts}
        for url in set(self._checks) - used:
            del self._checks[url]
