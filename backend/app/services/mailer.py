from __future__ import annotations

import asyncio
import smtplib
import ssl
from email.message import EmailMessage
from urllib.parse import unquote, urlsplit

from ..config import Settings


class MailError(RuntimeError):
    """The e-mail was not accepted by the mail server."""


class Mailer:
    """Sends plain e-mails through any SMTP provider: ``smtps://user:password@host:465``."""

    def __init__(self, settings: Settings):
        self._url = settings.smtp_url.get_secret_value()
        self._sender = settings.mail_from

    @property
    def configured(self) -> bool:
        return bool(self._url and self._sender)

    async def send(self, to: str, subject: str, text: str) -> None:
        if not self.configured:
            raise MailError("no mail server configured")
        message = EmailMessage()
        try:
            message["From"] = f"Flipus <{self._sender}>"
            message["To"] = to
            message["Subject"] = subject
            message.set_content(text)
            await asyncio.to_thread(self._deliver, message)
        except (OSError, ValueError, smtplib.SMTPException) as exc:
            raise MailError(type(exc).__name__) from exc

    def _deliver(self, message: EmailMessage) -> None:
        server = urlsplit(self._url)
        context = ssl.create_default_context()
        with smtplib.SMTP_SSL(server.hostname or "", server.port or 465, timeout=20, context=context) as smtp:
            smtp.login(unquote(server.username or ""), unquote(server.password or ""))
            smtp.send_message(message)
