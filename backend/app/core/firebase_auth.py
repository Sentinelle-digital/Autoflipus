from __future__ import annotations

import asyncio
import base64
import json
import re
import time
from typing import Any, Callable

import httpx
import rsa

JWKS_URL = "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com"
CLOCK_SKEW_SECONDS = 30
DEFAULT_CACHE_SECONDS = 3600
FORCE_REFRESH_MIN_SECONDS = 30
_UID_RE = re.compile(r"^[A-Za-z0-9_.-]{1,128}$")


class TokenVerificationError(RuntimeError):
    """Jetons Firebase ID absent, expiré, mal formé ou invalide (signature, audience, émetteur)."""


class TokenVerificationUnavailable(TokenVerificationError):
    """Clés publiques JWKS de Google momentanément inaccessibles ou invalides (panne, pas jeton)."""


def _b64url_decode(value: str) -> bytes:
    padding = "=" * (-len(value) % 4)
    return base64.urlsafe_b64decode(value + padding)


def _is_number(value: Any) -> bool:
    return isinstance(value, (int, float)) and not isinstance(value, bool)


def _max_age_seconds(cache_control: str) -> int:
    match = re.search(r"max-age=(\d+)", cache_control or "", re.IGNORECASE)
    if not match:
        return DEFAULT_CACHE_SECONDS
    return max(60, min(86400, int(match.group(1))))


def _parse_jwks(payload: Any) -> dict[str, rsa.PublicKey]:
    """Accepte le format JWKS standard (liste) et l'ancien format Google (dict par kid)."""
    if not isinstance(payload, dict):
        raise TokenVerificationError("invalid JWKS payload")
    raw_keys = payload.get("keys")
    entries: list[dict[str, Any]] = []
    if isinstance(raw_keys, list):
        entries = [item for item in raw_keys if isinstance(item, dict)]
    elif isinstance(raw_keys, dict):
        entries = [
            {"kid": kid, **value}
            for kid, value in raw_keys.items()
            if isinstance(value, dict)
        ]
    keys: dict[str, rsa.PublicKey] = {}
    for item in entries:
        kid = str(item.get("kid") or "").strip()
        if not kid:
            continue
        try:
            n = int.from_bytes(_b64url_decode(str(item["n"])), "big")
            e = int.from_bytes(_b64url_decode(str(item["e"])), "big")
            keys[kid] = rsa.PublicKey(n, e)
        except (KeyError, TypeError, ValueError):
            continue
    if not keys:
        raise TokenVerificationError("empty JWKS key set")
    return keys


class FirebaseTokenVerifier:
    """Vérifie les jetons Firebase ID (JWT RS256) avec les clés publiques JWKS de Google.

    Le champ ``sub`` vérifié est l'uid Firebase du compte. Les clés sont mises en cache selon
    le ``Cache-Control: max-age`` de Google ; un ``kid`` inconnu déclenche au plus un rechargement
    forcé toutes les 30 s (anti-abus). Aucun jeton brut n'est journalisé.
    """

    def __init__(
        self,
        project_id: str,
        *,
        client: httpx.AsyncClient | None = None,
        jwks_url: str = JWKS_URL,
        clock: Callable[[], float] = time.time,
    ):
        self._project_id = (project_id or "").strip()
        self._client = client or httpx.AsyncClient(timeout=10.0, follow_redirects=True)
        self._owns_client = client is None
        self._jwks_url = jwks_url
        self._clock = clock
        self._keys: dict[str, rsa.PublicKey] = {}
        self._keys_expire_at = 0.0
        self._last_load_at = float("-inf")
        self._lock = asyncio.Lock()

    async def _load_keys(self, *, force: bool = False) -> dict[str, rsa.PublicKey]:
        now = self._clock()
        if force and (now - self._last_load_at) < FORCE_REFRESH_MIN_SECONDS:
            return self._keys
        if not force and self._keys and now < self._keys_expire_at:
            return self._keys
        async with self._lock:
            now = self._clock()
            if force and (now - self._last_load_at) < FORCE_REFRESH_MIN_SECONDS:
                return self._keys
            if not force and self._keys and now < self._keys_expire_at:
                return self._keys
            try:
                response = await self._client.get(self._jwks_url)
            except httpx.HTTPError as exc:
                raise TokenVerificationUnavailable(f"JWKS network error: {type(exc).__name__}") from exc
            if not (200 <= response.status_code < 300):
                raise TokenVerificationUnavailable(f"JWKS HTTP {response.status_code}")
            try:
                payload = response.json()
            except ValueError as exc:
                raise TokenVerificationUnavailable("invalid JWKS JSON") from exc
            try:
                keys = _parse_jwks(payload)
            except TokenVerificationError as exc:
                raise TokenVerificationUnavailable(str(exc)) from exc
            ttl = _max_age_seconds(response.headers.get("Cache-Control", ""))
            self._keys = keys
            self._keys_expire_at = now + ttl
            self._last_load_at = now
            return keys

    async def verify(self, token: str) -> str:
        token = (token or "").strip()
        if not self._project_id:
            raise TokenVerificationError("Firebase project_id is not configured")
        if not token:
            raise TokenVerificationError("missing token")
        parts = token.split(".")
        if len(parts) != 3 or not all(parts):
            raise TokenVerificationError("malformed token")
        try:
            header = json.loads(_b64url_decode(parts[0]))
            claims = json.loads(_b64url_decode(parts[1]))
            signature = _b64url_decode(parts[2])
        except Exception as exc:  # noqa: BLE001 - any decode error means malformed token
            raise TokenVerificationError("malformed token") from exc
        if not isinstance(header, dict) or not isinstance(claims, dict):
            raise TokenVerificationError("malformed token")
        if header.get("alg") != "RS256":
            raise TokenVerificationError("unsupported algorithm")
        kid = str(header.get("kid") or "").strip()
        if not kid:
            raise TokenVerificationError("missing key id")

        keys = await self._load_keys()
        key = keys.get(kid)
        if key is None:
            # Rotation de clé possible : un seul rechargement forcé.
            keys = await self._load_keys(force=True)
            key = keys.get(kid)
        if key is None:
            raise TokenVerificationError("unknown signing key")

        signing_input = f"{parts[0]}.{parts[1]}".encode("ascii", errors="strict")
        try:
            valid_signature = rsa.verify(signing_input, signature, key)
        except Exception:  # noqa: BLE001 - rsa.VerificationError or malformed signature
            valid_signature = False
        if not valid_signature:
            raise TokenVerificationError("invalid signature")

        now = self._clock()
        if claims.get("aud") != self._project_id:
            raise TokenVerificationError("invalid audience")
        if claims.get("iss") != f"https://securetoken.google.com/{self._project_id}":
            raise TokenVerificationError("invalid issuer")
        exp = claims.get("exp")
        if not _is_number(exp) or exp <= now:
            raise TokenVerificationError("token expired")
        iat = claims.get("iat")
        if not _is_number(iat) or iat > now + CLOCK_SKEW_SECONDS:
            raise TokenVerificationError("invalid issued-at")
        auth_time = claims.get("auth_time")
        if auth_time is not None and (not _is_number(auth_time) or auth_time > now + CLOCK_SKEW_SECONDS):
            raise TokenVerificationError("invalid auth_time")
        uid = str(claims.get("sub") or "").strip()
        if not uid or not _UID_RE.fullmatch(uid):
            raise TokenVerificationError("invalid subject")
        return uid

    async def aclose(self) -> None:
        if self._owns_client:
            await self._client.aclose()
