from __future__ import annotations

import logging
import secrets
import time
from dataclasses import dataclass
from datetime import datetime, timezone
from typing import Any

from ..config import Settings
from ..core.client_rate_limit import ClientRateLimiter
from ..core.normalize import clean_text
from ..storage.repository import Repository
from .alerts import AlertDeliveryError
from .billing import BillingService
from .entitlements import EntitlementService, EntitlementStoreError, string_field
from .mailer import Mailer, MailError
from .trial import TrialError, TrialRefused, TrialService

logger = logging.getLogger(__name__)

# Server-only collections (firestore.rules denies everything that is not listed there).
RESERVATIONS = "proReservations"
WITHDRAWALS = "withdrawals"
# Document whose field ``uids`` lists the accounts (comma separated) told about reservations.
OWNER_DOCUMENT = "serverConfig/owner"


@dataclass(frozen=True)
class Withdrawal:
    reference: str
    received_at: datetime
    emailed: bool


class SalesDesk:
    """Everything around the payment itself: reservations before sales open, withdrawals after."""

    def __init__(
        self,
        settings: Settings,
        repository: Repository,
        entitlements: EntitlementService,
        billing: BillingService,
        trial: TrialService,
        notifier: Any,
        mailer: Mailer | None = None,
        *,
        clock=time.time,
    ):
        self._settings = settings
        self._repository = repository
        self._entitlements = entitlements
        self._billing = billing
        self._trial = trial
        self._notifier = notifier
        self._mailer = mailer or Mailer(settings)
        self._clock = clock
        # Each withdrawal sends an e-mail to the address typed: keep it useless for spam.
        self.withdrawal_limiter = ClientRateLimiter(3)

    def _now(self) -> datetime:
        return datetime.fromtimestamp(int(self._clock()), timezone.utc)

    async def is_reserved(self, uid: str) -> bool:
        return bool(await self._entitlements.read_document(f"{RESERVATIONS}/{uid}"))

    async def reserve(self, uid: str) -> None:
        """Remember that this account wants Pro. No price, no card, no obligation."""
        # Same lock as the deletion of an account: no reservation may outlive its account.
        async with self._billing.sync_lock:
            is_new = await self._entitlements.create_document(
                f"{RESERVATIONS}/{uid}", {"createdAt": {"timestampValue": self._now().isoformat()}}
            )
        if is_new:
            logger.info("pro_reserved", extra={"event": "pro_reserved"})
            await self.tell_owner("Nouvelle réservation Pro", "Quelqu'un vient de réserver Flipus Pro dans l'appli.")

    async def _push(self, uid: str, title: str, body: str) -> int:
        """Notify every phone of this account that has a saved alert. Never raises."""
        rules, _ = self._repository.list_alerts(limit=100, offset=0, user_id=uid)
        sent = 0
        for token in {clean_text(rule.get("fcm_token")) for rule in rules} - {""}:
            try:
                await self._notifier.send_fcm(token, {"notice": {"title": title, "body": body}})
                sent += 1
            except AlertDeliveryError as exc:
                logger.warning("notice_failed", extra={"event": "notice_failed", "error": str(exc)[:200]})
        return sent

    async def tell_owner(self, title: str, body: str) -> None:
        """Best effort: what is announced is already stored."""
        sent = 0
        try:
            uids = string_field(await self._entitlements.read_document(OWNER_DOCUMENT), "uids")
        except EntitlementStoreError:
            uids = ""
        for uid in filter(None, (item.strip() for item in uids.split(","))):
            sent += await self._push(uid, title, body)
        if self._mailer.configured:
            try:
                await self._mailer.send(self._settings.mail_from, title, body)
                sent += 1
            except MailError as exc:
                logger.warning("owner_mail_failed", extra={"event": "owner_mail_failed", "error": str(exc)})
        if not sent:
            logger.warning("owner_not_told", extra={"event": "owner_not_told"})

    async def announce_opening(self) -> int:
        """Tell the people who reserved that Pro is on sale, once each. Safe to run at every start."""
        if not self._billing.live:
            return 0
        told = 0
        for uid, fields in await self._entitlements.list_documents(RESERVATIONS):
            if fields.get("toldAt"):
                continue
            text = (
                "Tu avais réservé Flipus Pro : il est maintenant disponible, à 19,99 € par mois. "
                "Ouvre l'appli, page Compte, pour le prendre. Sans action de ta part, rien n'est débité."
            )
            sent = await self._push(uid, "Flipus Pro est ouvert", text)
            try:
                await self._mailer.send(await self._trial.verified_email(uid), "Flipus Pro est ouvert", text)
                sent += 1
            except (MailError, TrialError, TrialRefused) as exc:
                logger.warning("opening_mail_failed", extra={"event": "opening_mail_failed", "error": str(exc)})
            if sent:
                await self._entitlements.write_document(
                    f"{RESERVATIONS}/{uid}", {"toldAt": {"timestampValue": self._now().isoformat()}}
                )
                told += 1
        logger.info("opening_announced", extra={"event": "opening_announced", "told": told})
        return told

    async def withdraw(self, name: str, contract: str, email: str) -> Withdrawal:
        """Store a withdrawal, then acknowledge it by e-mail with its content, date and time."""
        reference = secrets.token_hex(5).upper()
        received_at = self._now()
        await self._entitlements.create_document(
            f"{WITHDRAWALS}/{reference}",
            {
                "name": {"stringValue": name},
                "contract": {"stringValue": contract},
                "email": {"stringValue": email},
                "receivedAt": {"timestampValue": received_at.isoformat()},
            },
        )
        moment = received_at.strftime("%d/%m/%Y à %H:%M:%S (UTC)")
        try:
            await self._mailer.send(
                email,
                f"Accusé de réception de ta rétractation {reference}",
                "Nous avons bien reçu ta déclaration de rétractation.\n\n"
                f"Reçue le : {moment}\nRéférence : {reference}\nNom : {name}\nContrat : {contract}\n"
                f"E-mail : {email}\n"
                "Déclaration : je renonce à mon contrat Flipus Pro.\n\n"
                "Tu seras remboursé dans les 14 jours, sur le moyen de paiement utilisé. Garde cet e-mail.",
            )
            emailed = True
        except MailError as exc:
            logger.error("withdrawal_mail_failed", extra={"event": "withdrawal_mail_failed", "error": str(exc)})
            emailed = False
        note = "" if emailed else " L'accusé de réception n'est pas parti : envoie-le à la main."
        await self.tell_owner(
            "Rétractation à traiter",
            f"Référence {reference}, dans Firestore ({WITHDRAWALS}). Résilie et rembourse dans Stripe sous 14 jours.{note}",
        )
        return Withdrawal(reference, received_at, emailed)
