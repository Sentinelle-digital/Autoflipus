from __future__ import annotations

import asyncio
import hashlib
import hmac
import logging
import time
from dataclasses import dataclass
from datetime import datetime, timezone
from typing import Any

import httpx

from ..config import Settings
from .entitlements import PRO_PLANS, EntitlementService, effective_plan, string_field

logger = logging.getLogger(__name__)

STRIPE_API = "https://api.stripe.com"
# Pinned: a change of the account's default version must not change what this code receives.
STRIPE_VERSION = "2026-12-16.endive"
SIGNATURE_TOLERANCE_SECONDS = 300
# Shared Stripe account: everything created for Flipus carries this mark, the rest is ignored.
APP_TAG = "flipus"
# past_due: the card was refused at renewal and Stripe is still retrying; access stays meanwhile.
ACTIVE_STATUSES = {"active", "trialing", "past_due"}
ENDED_STATUSES = {"canceled", "incomplete_expired"}
# The second one: payment methods that take a few days to confirm.
CHECKOUT_EVENTS = {"checkout.session.completed", "checkout.session.async_payment_succeeded"}
SUBSCRIPTION_EVENTS = {
    "customer.subscription.created",
    "customer.subscription.updated",
    "customer.subscription.deleted",
    "customer.subscription.paused",
    "customer.subscription.resumed",
}


class BillingError(RuntimeError):
    """Stripe refused the request or could not be reached."""


class BillingNotConfigured(BillingError):
    """No usable Stripe key, or this account may not pay yet."""


class AlreadySubscribed(BillingError):
    """The account already has a paid plan."""


class NoSubscription(BillingError):
    """The account never paid through Stripe."""


class InvalidSignature(BillingError):
    """The webhook does not come from Stripe."""


@dataclass(frozen=True)
class Offer:
    """A monthly plan, or a pack of AI credits paid once."""

    name: str
    amount_cents: int
    plan: str = ""
    credits: int = 0

    @property
    def lookup_key(self) -> str:
        """Holds the amount: a new price gets its own Stripe price, current subscribers keep theirs."""
        kind = f"{self.plan.lower()}_monthly" if self.plan else f"credits_{self.credits}"
        return f"flipus_{kind}_{self.amount_cents}"


# Same prices as OfferCatalog in the app (domain/monetization/Monetization.kt).
OFFERS = {
    "pro_monthly": Offer("Flipus Pro", 1999, plan="PRO"),
    "credits_20": Offer("Flipus : 20 crédits IA", 499, credits=20),
    "credits_60": Offer("Flipus : 60 crédits IA", 1199, credits=60),
}


def verify_signature(payload: bytes, header: str, secret: str, now: float) -> None:
    """Check the Stripe-Signature header: https://docs.stripe.com/webhooks#verify-manually"""
    timestamp = ""
    signatures: list[str] = []
    for item in (header or "").split(","):
        key, _, value = item.strip().partition("=")
        if key == "t":
            timestamp = value
        elif key == "v1":
            signatures.append(value)
    if not secret or not timestamp.isdecimal() or not signatures:
        raise InvalidSignature("missing signature")
    expected = hmac.new(secret.encode(), timestamp.encode() + b"." + payload, hashlib.sha256).hexdigest()
    if not any(hmac.compare_digest(expected.encode(), item.encode()) for item in signatures):
        raise InvalidSignature("signature mismatch")
    if abs(now - int(timestamp)) > SIGNATURE_TOLERANCE_SECONDS:
        raise InvalidSignature("signature too old")


class BillingService:
    """Sells the plans and credits with Stripe Checkout and copies the result in the user's entitlement.

    Stripe is the only source of truth: a webhook only says which customer changed, then the
    subscriptions are read again. Late, repeated or reordered webhooks therefore do no harm.
    """

    def __init__(
        self,
        settings: Settings,
        entitlements: EntitlementService,
        *,
        client: httpx.AsyncClient | None = None,
        clock=time.time,
    ):
        self._settings = settings
        self._entitlements = entitlements
        self._client = client or httpx.AsyncClient(timeout=20.0)
        self._owns_client = client is None
        self._clock = clock
        # Also held while an account is deleted, so that no webhook writes its plan back meanwhile.
        self.sync_lock = asyncio.Lock()
        self._price_ids: dict[str, str] = {}
        self._portal_configuration = ""
        self._test_uids = {uid.strip() for uid in settings.stripe_test_uids.get_secret_value().split(",") if uid.strip()}
        if settings.stripe_secret_key.get_secret_value() and not self.configured:
            logger.warning("billing_disabled", extra={"event": "billing_disabled"})

    @property
    def _key(self) -> str:
        return self._settings.stripe_secret_key.get_secret_value()

    @property
    def live(self) -> bool:
        return self._key.startswith(("sk_live_", "rk_live_"))

    @property
    def configured(self) -> bool:
        if not self._settings.stripe_webhook_secret.get_secret_value() or not self._settings.public_base_url:
            return False
        if self.live:
            return self._settings.stripe_live_enabled
        return self._key.startswith(("sk_test_", "rk_test_"))

    def _allowed(self, uid: str) -> bool:
        """In test mode anyone could "pay" with Stripe's public test card: only listed testers may."""
        return self.live or uid in self._test_uids

    def _require_access(self, uid: str) -> None:
        if not self.configured or not self._allowed(uid):
            raise BillingNotConfigured("billing is not open for this account")

    @property
    def _customer_field(self) -> str:
        """Test and live customers are different worlds in Stripe: never mix their ids."""
        return "stripeCustomerId" if self.live else "stripeTestCustomerId"

    async def _stripe(
        self,
        method: str,
        path: str,
        data: dict[str, str] | None = None,
        *,
        params: dict[str, str] | None = None,
        idempotency_key: str = "",
    ) -> dict[str, Any]:
        headers = {"Authorization": f"Bearer {self._key}", "Stripe-Version": STRIPE_VERSION}
        if idempotency_key:
            headers["Idempotency-Key"] = idempotency_key
        try:
            response = await self._client.request(
                method, f"{STRIPE_API}{path}", data=data, params=params, headers=headers
            )
        except httpx.HTTPError as exc:
            raise BillingError(f"Stripe network error: {type(exc).__name__}") from exc
        try:
            payload = response.json()
        except ValueError:
            payload = None
        if not (200 <= response.status_code < 300) or not isinstance(payload, dict):
            error = payload.get("error") if isinstance(payload, dict) else None
            code = str(error.get("code") or error.get("type") or "") if isinstance(error, dict) else ""
            raise BillingError(f"Stripe HTTP {response.status_code} {code}".strip())
        return payload

    async def _price_id(self, offer: Offer) -> str:
        """Find the price in Stripe, or create it (with its product) the first time."""
        cached = self._price_ids.get(offer.lookup_key)
        if cached:
            return cached
        found = await self._stripe(
            "GET", "/v1/prices", params={"lookup_keys[]": offer.lookup_key, "active": "true", "limit": "1"}
        )
        prices = found.get("data") or []
        price = prices[0] if prices else await self._stripe(
            "POST",
            "/v1/prices",
            {
                "lookup_key": offer.lookup_key,
                "currency": "eur",
                "unit_amount": str(offer.amount_cents),
                "tax_behavior": "inclusive",
                **({"recurring[interval]": "month"} if offer.plan else {}),
                "product_data[name]": offer.name,
                "product_data[metadata][app]": APP_TAG,
            },
            idempotency_key=f"price-{offer.lookup_key}",
        )
        self._price_ids[offer.lookup_key] = str(price["id"])
        return self._price_ids[offer.lookup_key]

    async def _customer_id(self, uid: str, fields: dict[str, Any]) -> str:
        existing = string_field(fields, self._customer_field)
        if existing:
            return existing
        customer = await self._stripe(
            "POST",
            "/v1/customers",
            {"metadata[app]": APP_TAG, "metadata[firebase_uid]": uid},
            idempotency_key=f"customer-{uid}",
        )
        customer_id = str(customer["id"])
        await self._entitlements.write_fields(uid, {self._customer_field: {"stringValue": customer_id}})
        return customer_id

    async def _subscriptions(self, uid: str, customer_id: str) -> list[dict[str, Any]]:
        """Every Flipus subscription of this account, ended ones included."""
        listed = await self._stripe(
            "GET", "/v1/subscriptions", params={"customer": customer_id, "status": "all", "limit": "100"}
        )
        found = []
        for subscription in listed.get("data") or []:
            metadata = subscription.get("metadata") or {}
            if metadata.get("app") == APP_TAG and metadata.get("firebase_uid") == uid:
                found.append(subscription)
        return found

    async def _active_plan(self, uid: str, customer_id: str) -> str:
        """Best plan among the customer's running Flipus subscriptions, FREE when there is none."""
        plans = {
            subscription["metadata"].get("plan")
            for subscription in await self._subscriptions(uid, customer_id)
            if subscription.get("status") in ACTIVE_STATUSES
        }
        return next((plan for plan in ("BUSINESS", "PRO") if plan in plans), "FREE")

    async def _close_payment_pages(self, customer_id: str) -> None:
        opened = await self._stripe(
            "GET", "/v1/checkout/sessions", params={"customer": customer_id, "status": "open", "limit": "100"}
        )
        for session in opened.get("data") or []:
            await self._stripe("POST", f"/v1/checkout/sessions/{session['id']}/expire")

    async def close_account(self, uid: str) -> int:
        """Stop every payment of an account about to be deleted. Returns the subscriptions cancelled.

        Raises rather than leave a real subscription running for somebody who can no longer sign in.
        The Stripe customer and its invoices stay: they are the accounting records of past payments.
        """
        fields = await self._entitlements.read_fields(uid)
        if string_field(fields, "stripeCustomerId") and not self.live:
            raise BillingNotConfigured("this account may have a live subscription but there is no live key")
        customer_id = string_field(fields, self._customer_field)
        if not customer_id or not self._key:
            return 0
        # Pages first: one paid at the last second fails here, and a new try finds its subscription.
        await self._close_payment_pages(customer_id)
        running = [
            item for item in await self._subscriptions(uid, customer_id) if item.get("status") not in ENDED_STATUSES
        ]
        for subscription in running:
            await self._stripe("DELETE", f"/v1/subscriptions/{subscription['id']}")
        return len(running)

    async def create_checkout(self, uid: str, product: str) -> str:
        """Open a Stripe payment page for this account and return its address."""
        self._require_access(uid)
        offer = OFFERS[product]
        fields = await self._entitlements.read_fields(uid)
        if string_field(fields, "plan").upper() in PRO_PLANS:
            raise AlreadySubscribed("a paid plan is already active")
        customer_id = await self._customer_id(uid, fields)
        # Asked to Stripe too: right after a payment the webhook may not have arrived yet.
        if await self._active_plan(uid, customer_id) != "FREE":
            raise AlreadySubscribed("a subscription is already active")
        # A page left open in another tab could be paid as well: close it first.
        await self._close_payment_pages(customer_id)
        metadata = {"app": APP_TAG, "firebase_uid": uid}
        if offer.plan:
            metadata["plan"] = offer.plan
        else:
            metadata["credits"] = str(offer.credits)
        copy_to = "subscription_data" if offer.plan else "payment_intent_data"
        session = await self._stripe(
            "POST",
            "/v1/checkout/sessions",
            {
                "mode": "subscription" if offer.plan else "payment",
                "customer": customer_id,
                "line_items[0][price]": await self._price_id(offer),
                "line_items[0][quantity]": "1",
                "locale": "auto",
                "success_url": f"{self._settings.public_base_url}/paiement/merci",
                "cancel_url": f"{self._settings.public_base_url}/paiement/annule",
                **{f"metadata[{key}]": value for key, value in metadata.items()},
                **{f"{copy_to}[metadata][{key}]": value for key, value in metadata.items()},
            },
        )
        return str(session["url"])

    async def _portal_configuration_id(self) -> str:
        if self._portal_configuration:
            return self._portal_configuration
        listed = await self._stripe(
            "GET", "/v1/billing_portal/configurations", params={"active": "true", "limit": "100"}
        )
        found = [item for item in listed.get("data") or [] if (item.get("metadata") or {}).get("app") == APP_TAG]
        configuration = found[0] if found else await self._stripe(
            "POST",
            "/v1/billing_portal/configurations",
            {
                "metadata[app]": APP_TAG,
                "features[subscription_cancel][enabled]": "true",
                "features[subscription_cancel][mode]": "at_period_end",
                "features[payment_method_update][enabled]": "true",
                "features[invoice_history][enabled]": "true",
            },
            idempotency_key="portal-configuration",
        )
        self._portal_configuration = str(configuration["id"])
        return self._portal_configuration

    async def create_portal(self, uid: str) -> str:
        """Stripe page where the customer cancels, changes card and downloads invoices."""
        self._require_access(uid)
        customer_id = string_field(await self._entitlements.read_fields(uid), self._customer_field)
        if not customer_id:
            raise NoSubscription("no Stripe customer for this account")
        session = await self._stripe(
            "POST",
            "/v1/billing_portal/sessions",
            {
                "customer": customer_id,
                "configuration": await self._portal_configuration_id(),
                "return_url": f"{self._settings.public_base_url}/paiement/retour",
            },
        )
        return str(session["url"])

    def check_signature(self, payload: bytes, signature: str) -> None:
        if not self.configured:
            raise BillingNotConfigured("billing is not configured")
        verify_signature(
            payload, signature, self._settings.stripe_webhook_secret.get_secret_value(), self._clock()
        )

    async def handle_event(self, event: dict[str, Any]) -> bool:
        """Apply a verified webhook. True when the user's plan or credits were updated."""
        kind = event.get("type")
        if kind not in SUBSCRIPTION_EVENTS | CHECKOUT_EVENTS or bool(event.get("livemode")) != self.live:
            return False
        data = event.get("data")
        item = data.get("object") if isinstance(data, dict) else None
        if not isinstance(item, dict):
            return False
        metadata = item.get("metadata") or {}
        uid = str(metadata.get("firebase_uid") or "")
        customer = item.get("customer")
        customer_id = str(customer.get("id") if isinstance(customer, dict) else customer or "")
        if metadata.get("app") != APP_TAG or not uid or not customer_id or not self._allowed(uid):
            return False
        if kind in CHECKOUT_EVENTS and item.get("mode") == "payment":
            credits = int(metadata.get("credits") or 0)
            if item.get("payment_status") != "paid" or credits <= 0:
                return False
            # Buying needs a plan document (it holds the customer id): none means a deleted account.
            if not await self._entitlements.read_fields(uid):
                logger.warning("billing_payment_without_account", extra={"event": "billing_payment_without_account"})
                return False
            added = await self._entitlements.add_credits(uid, credits, str(item["id"]))
            logger.info("billing_credits", extra={"event": "billing_credits", "added": added})
            return added
        # One at a time: an older read must not overwrite a newer one.
        async with self.sync_lock:
            return await self._sync_plan(uid, customer_id)

    async def _sync_plan(self, uid: str, customer_id: str) -> bool:
        plan = await self._active_plan(uid, customer_id)
        fields = await self._entitlements.read_fields(uid)
        if not fields and plan == "FREE":
            return False  # Deleted account: Stripe reports the cancellation, nothing to write back.
        given_by_hand = effective_plan({"plan": fields.get("plan")}) != "FREE" and (
            string_field(fields, "billingProvider") != "stripe"
        )
        if given_by_hand:
            logger.info("billing_plan_kept", extra={"event": "billing_plan_kept"})
            return False
        now = datetime.fromtimestamp(self._clock(), tz=timezone.utc)
        await self._entitlements.write_fields(
            uid,
            {
                "plan": {"stringValue": plan},
                "billingProvider": {"stringValue": "stripe"},
                "updatedAt": {"timestampValue": now.strftime("%Y-%m-%dT%H:%M:%SZ")},
                self._customer_field: {"stringValue": customer_id},
            },
        )
        logger.info("billing_plan_updated", extra={"event": "billing_plan_updated", "plan": plan})
        return True

    async def aclose(self) -> None:
        if self._owns_client:
            await self._client.aclose()
