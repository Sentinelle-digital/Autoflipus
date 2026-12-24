from __future__ import annotations

import asyncio
import json
import os
from typing import Any

import httpx

SCOPE_FCM = "https://www.googleapis.com/auth/firebase.messaging"
SCOPE_FIRESTORE = "https://www.googleapis.com/auth/datastore"
# Needed to delete a sign-in account (Identity Toolkit); also covers Firestore.
SCOPE_CLOUD_PLATFORM = "https://www.googleapis.com/auth/cloud-platform"


class _GoogleResponse:
    def __init__(self, response: httpx.Response):
        self.status = response.status_code
        self.headers = dict(response.headers)
        self.data = response.content


class HttpxGoogleTransport:
    """Minimal google-auth Request transport backed by httpx (no requests dependency)."""

    def __init__(self, timeout: float = 20.0):
        self._timeout = timeout

    def __call__(self, url, method="GET", body=None, headers=None, timeout=None, **kwargs):
        try:
            with httpx.Client(timeout=timeout or self._timeout, follow_redirects=True) as client:
                response = client.request(method, url, content=body, headers=headers)
        except httpx.HTTPError as exc:
            raise RuntimeError(f"Google token endpoint error: {type(exc).__name__}") from exc
        return _GoogleResponse(response)


class FirebaseConfigError(RuntimeError):
    """Raised when Firebase credentials are missing or invalid."""


def resolve_firebase_project_id(
    *,
    credentials_file: str = "",
    credentials_json: str = "",
    project_id: str = "",
) -> str:
    """Resolve the Firebase project id from settings, inline service account JSON or file."""
    explicit = (project_id or "").strip()
    if explicit:
        return explicit
    info: Any = None
    raw = (credentials_json or "").strip()
    if raw:
        try:
            info = json.loads(raw)
        except ValueError:
            info = None
        if isinstance(info, dict):
            resolved = str(info.get("project_id") or "").strip()
            if resolved:
                return resolved
    path = (credentials_file or "").strip() or os.getenv("GOOGLE_APPLICATION_CREDENTIALS", "").strip()
    if path and os.path.isfile(path):
        try:
            with open(path, "r", encoding="utf-8") as handle:
                info = json.load(handle)
        except (OSError, ValueError):
            info = None
        if isinstance(info, dict):
            return str(info.get("project_id") or "").strip()
    return ""


class FirebaseTokenProvider:
    """Lazily load a Google service account and provide OAuth2 access tokens.

    Credentials come from, in order: inline JSON (AUTOFLIP_FIREBASE_CREDENTIALS_JSON) or a
    service-account file (AUTOFLIP_FIREBASE_CREDENTIALS_FILE / GOOGLE_APPLICATION_CREDENTIALS).
    Secrets are never logged. google-auth is imported only when a token is requested.
    """

    def __init__(
        self,
        *,
        scope: str,
        credentials_file: str = "",
        credentials_json: str = "",
        project_id: str = "",
    ):
        self._scope = scope
        self._credentials_file = (credentials_file or "").strip()
        self._credentials_json = (credentials_json or "").strip()
        self._project_id = (project_id or "").strip()
        self._credentials: Any = None
        self._token: str = ""
        self._token_expiry: float = 0.0
        self._lock = asyncio.Lock()

    @property
    def project_id(self) -> str:
        return self._project_id

    def _refresh_sync(self) -> tuple[str, str]:
        try:
            from google.oauth2 import service_account
        except ImportError as exc:  # pragma: no cover - dependency is in requirements.txt
            raise FirebaseConfigError("google-auth is required for Firebase features") from exc

        if self._credentials is None:
            if self._credentials_json:
                try:
                    info = json.loads(self._credentials_json)
                except ValueError as exc:
                    raise FirebaseConfigError("Firebase credentials JSON is invalid") from exc
                if not isinstance(info, dict):
                    raise FirebaseConfigError("Firebase credentials JSON must be an object")
                try:
                    self._credentials = service_account.Credentials.from_service_account_info(
                        info, scopes=[self._scope]
                    )
                except Exception as exc:
                    raise FirebaseConfigError("Firebase credentials JSON is invalid") from exc
            else:
                path = self._credentials_file or os.getenv("GOOGLE_APPLICATION_CREDENTIALS", "").strip()
                if not path:
                    raise FirebaseConfigError("Firebase credentials are not configured")
                if not os.path.isfile(path):
                    raise FirebaseConfigError("Firebase credentials file does not exist")
                try:
                    self._credentials = service_account.Credentials.from_service_account_file(
                        path, scopes=[self._scope]
                    )
                except Exception as exc:
                    raise FirebaseConfigError("Firebase credentials file is invalid") from exc
            if not self._project_id:
                self._project_id = str(getattr(self._credentials, "project_id", "") or "")
        if not self._credentials.valid or self._credentials.expired:
            self._credentials.refresh(HttpxGoogleTransport())
        token = str(self._credentials.token or "")
        if not token:
            raise FirebaseConfigError("Firebase token refresh returned an empty token")
        self._token = token
        expiry = getattr(self._credentials, "expiry", None)
        try:
            self._token_expiry = float(expiry.timestamp()) if expiry is not None else 0.0
        except (AttributeError, ValueError, OSError):
            self._token_expiry = 0.0
        return token, self._project_id

    async def get_access_token(self) -> str:
        if self._token and self._token_expiry > 0:
            import time

            if time.time() < self._token_expiry - 30:
                return self._token
        async with self._lock:
            token, project_id = await asyncio.to_thread(self._refresh_sync)
            if project_id and not self._project_id:
                self._project_id = project_id
            return token
