from __future__ import annotations

from ..core.net_guard import assert_public_url

import logging
from datetime import datetime, timezone
from typing import Any

import httpx

from ..config import Settings
from ..core.firebase import SCOPE_FCM, FirebaseConfigError, FirebaseTokenProvider
from ..core.normalize import canonical_seller_type, clean_text, matches_query
from ..models import Listing, utcnow
from ..storage.repository import Repository
from .browsers import AlertBrowsers

logger = logging.getLogger(__name__)

FCM_ENDPOINT = "https://fcm.googleapis.com/v1/projects/{project_id}/messages:send"

ANNOUNCED_KEPT = 5_000

PUSH_WORDS = {
    "fr": {"new": "Nouvelle annonce", "price": "Prix à vérifier", "advert": "Annonce"},
    "nl": {"new": "Nieuwe advertentie", "price": "Prijs te controleren", "advert": "Advertentie"},
}


class AlertDeliveryError(RuntimeError):
    """A notification could not be delivered. The alert event records the failure."""


def _iso(value: datetime) -> str:
    if value.tzinfo is None:
        value = value.replace(tzinfo=timezone.utc)
    return value.astimezone(timezone.utc).isoformat(timespec="seconds")


def matches_alert(listing: dict[str, Any], rule: dict[str, Any]) -> bool:
    """True when a listing matches every configured filter of an alert rule."""
    source = clean_text(listing.get("source")).lower()
    country = clean_text(listing.get("country")).upper()
    sources = [str(item).strip().lower() for item in (rule.get("sources") or []) if str(item).strip()]
    if sources and source not in sources:
        return False
    countries = [str(item).strip().upper() for item in (rule.get("countries") or []) if str(item).strip()]
    if countries and country not in countries:
        return False
    for key in ("brand", "model", "fuel", "gearbox", "body_type"):
        expected = clean_text(rule.get(key))
        if expected and clean_text(listing.get(key)).lower() != expected.lower():
            return False
    price = listing.get("price")
    if rule.get("min_price") is not None:
        if price is None or float(price) < float(rule["min_price"]):
            return False
    if rule.get("max_price") is not None:
        if price is None or float(price) > float(rule["max_price"]):
            return False
    for bound_key, field in (
        ("min_year", "year"),
        ("max_year", "year"),
        ("min_mileage_km", "mileage_km"),
        ("max_mileage_km", "mileage_km"),
    ):
        bound = rule.get(bound_key)
        if bound is None:
            continue
        raw_value = listing.get(field)
        if raw_value is None:
            return False
        value = int(raw_value)
        if bound_key.startswith("min_") and value < int(bound):
            return False
        if bound_key.startswith("max_") and value > int(bound):
            return False
    query = clean_text(rule.get("query"))
    if query and not matches_query(listing, query):
        return False
    return True


def alert_public(alert: dict[str, Any]) -> dict[str, Any]:
    """API representation of an alert rule. The raw FCM token is never returned."""
    return {
        "id": alert["id"],
        "name": alert["name"],
        "query": alert.get("query", ""),
        "sources": list(alert.get("sources") or []),
        "countries": list(alert.get("countries") or []),
        "brand": alert.get("brand", ""),
        "model": alert.get("model", ""),
        "fuel": alert.get("fuel", ""),
        "gearbox": alert.get("gearbox", ""),
        "body_type": alert.get("body_type", ""),
        "min_price": alert.get("min_price"),
        "max_price": alert.get("max_price"),
        "min_year": alert.get("min_year"),
        "max_year": alert.get("max_year"),
        "min_mileage_km": alert.get("min_mileage_km"),
        "max_mileage_km": alert.get("max_mileage_km"),
        "webhook_url": alert.get("webhook_url", ""),
        "fcm_token_configured": bool(alert.get("fcm_token")),
        "enabled": bool(alert.get("enabled")),
        "language": alert.get("language") or "fr",
        "created_at": alert.get("created_at"),
        "updated_at": alert.get("updated_at"),
        "last_triggered_at": alert.get("last_triggered_at"),
    }


def alert_rule_row(data: dict[str, Any]) -> dict[str, Any]:
    """Flatten a validated AlertRuleFields payload into repository row values."""
    return {
        "name": data["name"],
        "query": data.get("query", ""),
        "sources": list(data.get("sources") or []),
        "countries": list(data.get("countries") or []),
        "brand": data.get("brand", ""),
        "model": data.get("model", ""),
        "fuel": data.get("fuel", ""),
        "gearbox": data.get("gearbox", ""),
        "body_type": data.get("body_type", ""),
        "min_price": data.get("min_price"),
        "max_price": data.get("max_price"),
        "min_year": data.get("min_year"),
        "max_year": data.get("max_year"),
        "min_mileage_km": data.get("min_mileage_km"),
        "max_mileage_km": data.get("max_mileage_km"),
        "webhook_url": data.get("webhook_url", ""),
        "fcm_token": data.get("fcm_token", ""),
        "enabled": bool(data.get("enabled", True)),
        "language": data.get("language") or "fr",
        "user_id": data.get("user_id", ""),
    }


def listing_summary(listing: dict[str, Any]) -> dict[str, Any]:
    source = clean_text(listing.get("source"))
    source_id = clean_text(listing.get("source_listing_id"))
    images = [str(image) for image in (listing.get("images") or []) if str(image).strip()]
    image_url = clean_text(listing.get("image_url")) or (images[0] if images else "")
    price = listing.get("price")
    return {
        "id": f"{source}:{source_id}" if source else source_id,
        "source": source,
        "sourceId": source_id,
        "title": clean_text(listing.get("title")),
        "brand": clean_text(listing.get("brand")),
        "model": clean_text(listing.get("model")),
        "version": clean_text(listing.get("version")),
        "year": int(listing.get("year") or 0),
        "mileageKm": int(listing.get("mileage_km") or 0),
        "price": float(price) if price is not None else None,
        "currency": clean_text(listing.get("currency")) or "EUR",
        "fuel": clean_text(listing.get("fuel")),
        "gearbox": clean_text(listing.get("gearbox")),
        "bodyType": clean_text(listing.get("body_type")),
        "location": clean_text(listing.get("location")),
        "country": clean_text(listing.get("country")),
        "sellerType": canonical_seller_type(listing.get("seller_type")),
        "sellerName": clean_text(listing.get("seller_name")),
        "url": clean_text(listing.get("url")),
        "imageUrl": image_url,
        "images": images,
    }


class AlertNotifier:
    """Deliver alert payloads via webhook and Firebase Cloud Messaging HTTP v1."""

    def __init__(
        self,
        settings: Settings,
        *,
        client: httpx.AsyncClient | None = None,
        token_provider: Any = None,
        fcm_endpoint: str = FCM_ENDPOINT,
    ):
        self._settings = settings
        self._client = client or httpx.AsyncClient(
            timeout=settings.alert_webhook_timeout_seconds,
            follow_redirects=False,
        )
        self._owns_client = client is None
        # Injected clients are test doubles (MockTransport): no DNS check for them.
        self._check_public_urls = client is None
        self._token_provider = token_provider
        self._fcm_endpoint = fcm_endpoint

    def _provider(self) -> Any:
        if self._token_provider is None:
            self._token_provider = FirebaseTokenProvider(
                scope=SCOPE_FCM,
                credentials_file=self._settings.firebase_credentials_file,
                credentials_json=self._settings.firebase_credentials_json_value,
                project_id=self._settings.firebase_project_id,
            )
        return self._token_provider

    async def send_webhook(self, url: str, payload: dict[str, Any]) -> None:
        headers = {
            "User-Agent": "AutoFlipAlerts/1.0",
            "Content-Type": "application/json",
        }
        if self._check_public_urls:
            try:
                await assert_public_url(url)
            except ValueError as exc:
                raise AlertDeliveryError("webhook url refused (internal or non-https address)") from exc
        try:
            response = await self._client.post(url, json=payload, headers=headers)
        except httpx.HTTPError as exc:
            raise AlertDeliveryError(f"webhook network error: {type(exc).__name__}") from exc
        if not (200 <= response.status_code < 300):
            raise AlertDeliveryError(f"webhook HTTP {response.status_code}")

    @staticmethod
    def fcm_message(token: str, payload: dict[str, Any]) -> dict[str, Any]:
        if payload.get("browser"):
            return AlertNotifier.browser_message(token, payload)
        notice = payload.get("notice")
        if notice:  # A message from Flipus itself, about an advert when it has a url.
            message = {
                "token": token,
                "notification": {"title": notice["title"][:120], "body": notice["body"][:240]},
                "android": {"priority": "high"},
            }
            if notice.get("url"):
                message["data"] = {"url": notice["url"]}
            return {"message": message}
        alert = payload.get("alert") or {}
        listing = payload.get("listing") or {}
        title, body = AlertNotifier._advert_text(alert, listing)
        return {
            "message": {
                "token": token,
                "notification": {"title": title, "body": body},
                "data": {
                    "eventId": str(payload.get("eventId") or ""),
                    "alertId": str(alert.get("id") or ""),
                    "source": str(listing.get("source") or ""),
                    "sourceId": str(listing.get("sourceId") or ""),
                    "url": str(listing.get("url") or ""),
                },
                "android": {"priority": "high"},
            }
        }

    @staticmethod
    def _advert_text(alert: dict[str, Any], listing: dict[str, Any]) -> tuple[str, str]:
        words = PUSH_WORDS.get(alert.get("language") or "fr", PUSH_WORDS["fr"])
        price = listing.get("price")
        price_label = f"{float(price):.0f} €" if isinstance(price, (int, float)) else words["price"]
        return (
            f"{words['new']} — {alert.get('name') or 'Flipus'}"[:120],
            f"{listing.get('title') or words['advert']} • {price_label}"[:240],
        )

    @staticmethod
    def browser_message(token: str, payload: dict[str, Any]) -> dict[str, Any]:
        """Data only: web/public/sw.js shows it, and drops an advert this browser already announced."""
        notice, listing = payload.get("notice"), payload.get("listing") or {}
        if notice:
            data = {"title": notice["title"][:120], "body": notice["body"][:240]}
        else:
            title, body = AlertNotifier._advert_text(payload.get("alert") or {}, listing)
            data = {
                "title": title,
                "body": body,
                "id": str(listing.get("id") or ""),
                "url": str(listing.get("url") or ""),
                "image": str(listing.get("imageUrl") or ""),
            }
        return {
            "message": {
                "token": token,
                "data": data,
                # A computer switched off for a day does not need yesterday's adverts.
                "webpush": {"headers": {"Urgency": "high", "TTL": "43200"}},
            }
        }

    async def send_fcm(self, token: str, payload: dict[str, Any]) -> None:
        provider = self._provider()
        try:
            access_token = await provider.get_access_token()
        except FirebaseConfigError as exc:
            raise AlertDeliveryError(str(exc)) from exc
        except Exception as exc:  # token refresh errors
            raise AlertDeliveryError(f"FCM authentication failed: {type(exc).__name__}") from exc
        project_id = clean_text(getattr(provider, "project_id", "")) or self._settings.firebase_project_id
        if not project_id:
            raise AlertDeliveryError("Firebase project_id is not configured")
        url = self._fcm_endpoint.format(project_id=project_id)
        headers = {
            "Authorization": f"Bearer {access_token}",
            "Content-Type": "application/json",
        }
        try:
            response = await self._client.post(url, json=self.fcm_message(token, payload), headers=headers)
        except httpx.HTTPError as exc:
            raise AlertDeliveryError(f"FCM network error: {type(exc).__name__}") from exc
        if not (200 <= response.status_code < 300):
            raise AlertDeliveryError(f"FCM HTTP {response.status_code}")

    async def aclose(self) -> None:
        if self._owns_client:
            await self._client.aclose()


class AlertService:
    """Evaluate enabled alert rules on created listings and dispatch notifications."""

    def __init__(
        self,
        repository: Repository,
        settings: Settings,
        *,
        notifier: Any = None,
        entitlements: Any = None,
        browsers: AlertBrowsers | None = None,
        now=utcnow,
    ):
        self._repository = repository
        self._settings = settings
        self._notifier = notifier or AlertNotifier(settings)
        self._owns_notifier = notifier is None
        self._entitlements = entitlements
        self._browsers = browsers
        self._now = now
        # (device, advert) pairs already announced, oldest first.
        self._announced: dict[tuple[str, str], None] = {}

    @property
    def notifier(self) -> Any:
        return self._notifier

    async def active_rules(self) -> list[dict[str, Any]]:
        """Enabled rules whose owner still has the plan for them."""
        rules = self._repository.list_enabled_alerts()
        if self._entitlements is None:
            return rules
        return [
            rule
            for rule in rules
            if await self._entitlements.can_use_server_alerts(clean_text(rule.get("user_id")))
        ]

    async def _rule_allowed(self, rule: dict[str, Any]) -> bool:
        """Re-check the owner's plan at dispatch time so a downgrade stops pending alerts."""
        if self._entitlements is None:
            return True
        allowed = await self._entitlements.can_use_server_alerts(clean_text(rule.get("user_id")))
        if not allowed:
            logger.info(
                "alert_skipped_plan",
                extra={"event": "alert_skipped_plan", "alert_id": int(rule["id"])},
            )
        return allowed

    async def on_listing_created(self, listing: Listing) -> list[dict[str, Any]]:
        data = listing.model_dump()
        summary = listing_summary(data)
        events: list[dict[str, Any]] = []
        for rule in self._repository.list_enabled_alerts():
            # The match comes first: it is free, while reading a plan can cost a Firestore read.
            if not matches_alert(data, rule):
                continue
            if not await self._rule_allowed(rule):
                continue
            token = clean_text(rule.get("fcm_token")) or self._phone_of(clean_text(rule.get("user_id")))
            rule = {**rule, "fcm_token": token}
            created = await self._dispatch(rule, summary, skip_push=self._was_told(token, summary))
            if token and any(event["channel"] == "fcm" and event["status"] == "sent" for event in created):
                self._remember(token, summary)
            if created:
                await self._tell_browsers(rule, summary)
            events.extend(created)
        return events

    def _was_told(self, token: str, summary: dict[str, Any]) -> bool:
        """Two saved searches can match the same advert: one notification per device is enough."""
        return (token, summary["id"]) in self._announced

    def _remember(self, token: str, summary: dict[str, Any]) -> None:
        self._announced[(token, summary["id"])] = None
        while len(self._announced) > ANNOUNCED_KEPT:
            del self._announced[next(iter(self._announced))]

    async def _tell_browsers(self, rule: dict[str, Any], summary: dict[str, Any]) -> None:
        uid = clean_text(rule.get("user_id"))
        if self._browsers is None or not uid:
            return
        for browser in self._browsers.of(uid):
            if self._was_told(browser.token, summary):
                continue
            alert = {"id": int(rule["id"]), "name": rule["name"], "language": browser.language}
            try:
                await self._notifier.send_fcm(browser.token, {"browser": True, "alert": alert, "listing": summary})
                self._remember(browser.token, summary)
            except AlertDeliveryError as exc:
                logger.warning("browser_push_failed", extra={"event": "browser_push_failed", "error": str(exc)[:100]})
                if str(exc) == "FCM HTTP 404":
                    await self._drop_browser(uid, browser.token)

    async def _drop_browser(self, uid: str, token: str) -> None:
        """The person cleared this browser or took the permission back."""
        try:
            await self._browsers.remove(uid, token)
        except Exception as exc:  # Tried again with the next advert.
            logger.warning("browser_not_removed", extra={"event": "browser_not_removed", "error": str(exc)[:200]})

    def _phone_of(self, user_id: str) -> str:
        """An alert made in the web app has no phone: use the one of the same account's other alerts."""
        if not user_id:
            return ""
        rules, _ = self._repository.list_alerts(limit=100, offset=0, user_id=user_id)
        known = [rule for rule in rules if clean_text(rule.get("fcm_token"))]
        newest = max(known, key=lambda rule: str(rule.get("updated_at") or ""), default=None)
        return clean_text(newest["fcm_token"]) if newest else ""

    async def _dispatch(
        self, rule: dict[str, Any], summary: dict[str, Any], *, skip_push: bool = False
    ) -> list[dict[str, Any]]:
        """With skip_push, the event is still recorded for this rule but the phone stays silent."""
        channels: list[str] = []
        if clean_text(rule.get("webhook_url")):
            channels.append("webhook")
        if clean_text(rule.get("fcm_token")) and not skip_push:
            channels.append("fcm")
        if not channels:
            channels.append("stored")
        created: list[dict[str, Any]] = []
        timestamp_dt = self._now()
        timestamp = _iso(timestamp_dt)
        for channel in channels:
            status = "stored" if channel == "stored" else "pending"
            event_id = self._repository.create_alert_event(
                alert_id=int(rule["id"]),
                channel=channel,
                source=summary["source"],
                source_listing_id=summary["sourceId"],
                title=summary["title"],
                listing_url=summary["url"],
                price=summary["price"],
                currency=summary["currency"],
                status=status,
                created_at=timestamp,
                delivered_at=timestamp if channel == "stored" else None,
            )
            if event_id is None:
                continue
            event = {
                "id": event_id,
                "alert_id": int(rule["id"]),
                "channel": channel,
                "source": summary["source"],
                "source_listing_id": summary["sourceId"],
                "title": summary["title"],
                "listing_url": summary["url"],
                "price": summary["price"],
                "currency": summary["currency"],
                "status": status,
                "error": "",
                "created_at": timestamp,
                "delivered_at": timestamp if channel == "stored" else None,
            }
            if channel == "stored":
                self._repository.mark_alert_triggered(int(rule["id"]), timestamp)
                created.append(event)
                continue
            payload = {
                "event": "new_listing",
                "eventId": event_id,
                "createdAt": timestamp,
                "alert": {"id": int(rule["id"]), "name": rule["name"], "language": rule.get("language") or "fr"},
                "listing": summary,
            }
            try:
                if channel == "webhook":
                    await self._notifier.send_webhook(rule["webhook_url"], payload)
                else:
                    await self._notifier.send_fcm(rule["fcm_token"], payload)
            except Exception as exc:
                error = str(exc)[:500] or type(exc).__name__
                event["status"] = "failed"
                event["error"] = error
                event["delivered_at"] = None
                self._repository.finish_alert_event(event_id, status="failed", error=error)
                logger.warning(
                    "alert_delivery_failed",
                    extra={
                        "event": "alert_delivery_failed",
                        "alert_id": int(rule["id"]),
                        "alert_event_id": event_id,
                        "channel": channel,
                        "error_type": type(exc).__name__,
                    },
                )
            else:
                event["status"] = "sent"
                event["delivered_at"] = timestamp
                self._repository.finish_alert_event(event_id, status="sent", delivered_at=timestamp)
            self._repository.mark_alert_triggered(int(rule["id"]), timestamp)
            created.append(event)
        return created

    async def aclose(self) -> None:
        if self._owns_notifier:
            close = getattr(self._notifier, "aclose", None)
            if close is not None:
                result = close()
                if hasattr(result, "__await__"):
                    await result
