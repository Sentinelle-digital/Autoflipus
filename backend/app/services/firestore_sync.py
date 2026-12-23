from __future__ import annotations

from urllib.parse import quote

import logging
import re
from datetime import datetime, timezone
from typing import Any, Iterable

import httpx

from ..config import Settings
from ..core.firebase import SCOPE_FIRESTORE, FirebaseTokenProvider
from ..core.normalize import canonical_seller_type, clean_text
from ..storage.repository import Repository

logger = logging.getLogger(__name__)

FIRESTORE_ENDPOINT = (
    "https://firestore.googleapis.com/v1/projects/{project_id}/databases/{database_id}/documents/"
    "{collection}/{document_id}"
)
_DOCUMENT_ID_RE = re.compile(r"[^A-Za-z0-9_.-]+")


class FirestoreSyncError(RuntimeError):
    """A Firestore document could not be written."""


def _iso_string(value: Any) -> str:
    if isinstance(value, datetime):
        if value.tzinfo is None:
            value = value.replace(tzinfo=timezone.utc)
        return value.astimezone(timezone.utc).isoformat(timespec="seconds")
    return clean_text(value)


def firestore_value(value: Any) -> dict[str, Any]:
    """Encode a Python value using the Firestore REST ``Value`` JSON shape."""
    if value is None:
        return {"nullValue": None}
    if isinstance(value, bool):
        return {"booleanValue": value}
    if isinstance(value, int):
        return {"integerValue": str(value)}
    if isinstance(value, float):
        return {"doubleValue": value}
    if isinstance(value, datetime):
        return {"timestampValue": _iso_string(value)}
    if isinstance(value, (list, tuple)):
        values = [firestore_value(item) for item in value]
        array_value: dict[str, Any] = {"values": values} if values else {}
        return {"arrayValue": array_value}
    if isinstance(value, dict):
        return {"mapValue": {"fields": {str(key): firestore_value(item) for key, item in value.items()}}}
    return {"stringValue": clean_text(value)}


def firestore_fields(document: dict[str, Any]) -> dict[str, Any]:
    return {str(key): firestore_value(value) for key, value in document.items()}


def firestore_document_id(source: str, source_listing_id: str) -> str:
    raw = f"{clean_text(source)}_{clean_text(source_listing_id)}"
    safe = _DOCUMENT_ID_RE.sub("_", raw).strip("_.")
    return (safe or "listing")[:120]


def build_listing_document(listing: dict[str, Any]) -> dict[str, Any]:
    """Stable camelCase document shared with the Android Listing shape."""
    source = clean_text(listing.get("source"))
    source_id = clean_text(listing.get("source_listing_id"))
    images = [clean_text(image) for image in (listing.get("images") or []) if clean_text(image)]
    image_url = clean_text(listing.get("image_url")) or (images[0] if images else "")
    equipment = [clean_text(item) for item in (listing.get("equipment") or []) if clean_text(item)]
    price = listing.get("price")
    extra = listing.get("extra") if isinstance(listing.get("extra"), dict) else {}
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
        "powerHp": int(listing.get("power_hp") or 0),
        "gearbox": clean_text(listing.get("gearbox")),
        "bodyType": clean_text(listing.get("body_type")),
        "doors": int(listing.get("doors") or 0),
        "seats": int(listing.get("seats") or 0),
        "equipment": equipment,
        "location": clean_text(listing.get("location")),
        "country": clean_text(listing.get("country")),
        "originCountry": clean_text(listing.get("country")),
        "sellerType": canonical_seller_type(listing.get("seller_type")),
        "sellerName": clean_text(listing.get("seller_name")),
        "sellerPhone": clean_text(listing.get("seller_phone")),
        "url": clean_text(listing.get("url")),
        "listingUrl": clean_text(listing.get("url")),
        "imageUrl": image_url,
        "images": images,
        "summary": clean_text(listing.get("description")),
        "description": clean_text(listing.get("description")),
        "publishedLabel": clean_text(listing.get("published_label")),
        "firstSeen": _iso_string(listing.get("first_seen_at")),
        "lastSeen": _iso_string(listing.get("last_seen_at")),
        "isActive": bool(listing.get("is_active", True)),
        "sourceKind": clean_text(extra.get("network")) or "PLATEFORME",
        "groupUrl": clean_text(extra.get("group_url")),
    }


class FirestoreSyncService:
    """Optional mirror of scraped listings into Firestore through the REST API."""

    def __init__(
        self,
        settings: Settings,
        repository: Repository | None = None,
        *,
        client: httpx.AsyncClient | None = None,
        token_provider: Any = None,
        endpoint: str = FIRESTORE_ENDPOINT,
    ):
        self._settings = settings
        self._repository = repository
        self._client = client or httpx.AsyncClient(
            timeout=settings.http_timeout_seconds,
            follow_redirects=True,
        )
        self._owns_client = client is None
        self._token_provider = token_provider
        self._endpoint = endpoint

    @property
    def enabled(self) -> bool:
        return bool(self._settings.firestore_sync_enabled)

    def _provider(self) -> Any:
        if self._token_provider is None:
            self._token_provider = FirebaseTokenProvider(
                scope=SCOPE_FIRESTORE,
                credentials_file=self._settings.firebase_credentials_file,
                credentials_json=self._settings.firebase_credentials_json_value,
                project_id=self._settings.firebase_project_id,
            )
        return self._token_provider

    async def sync_listing(self, listing: dict[str, Any]) -> None:
        if not self.enabled:
            return
        provider = self._provider()
        try:
            access_token = await provider.get_access_token()
        except Exception as exc:
            raise FirestoreSyncError(f"Firestore authentication failed: {type(exc).__name__}") from exc
        project_id = clean_text(getattr(provider, "project_id", "")) or self._settings.firebase_project_id
        if not project_id:
            raise FirestoreSyncError("Firebase project_id is not configured")
        document = build_listing_document(listing)
        url = self._endpoint.format(
            project_id=project_id,
            database_id=quote(self._settings.firestore_database_id, safe="()"),
            collection=self._settings.firestore_collection,
            document_id=firestore_document_id(document["source"], document["sourceId"]),
        )
        headers = {
            "Authorization": f"Bearer {access_token}",
            "Content-Type": "application/json",
        }
        try:
            response = await self._client.patch(url, json={"fields": firestore_fields(document)}, headers=headers)
        except httpx.HTTPError as exc:
            raise FirestoreSyncError(f"Firestore network error: {type(exc).__name__}") from exc
        if not (200 <= response.status_code < 300):
            raise FirestoreSyncError(f"Firestore HTTP {response.status_code}")

    async def sync_listings(self, listings: Iterable[dict[str, Any]]) -> dict[str, int]:
        if not self.enabled:
            return {"synced": 0, "failed": 0}
        synced = 0
        failed = 0
        for listing in listings:
            try:
                await self.sync_listing(listing)
            except Exception as exc:
                failed += 1
                logger.warning(
                    "firestore_sync_failed",
                    extra={
                        "event": "firestore_sync_failed",
                        "source": clean_text(listing.get("source")),
                        "source_id": clean_text(listing.get("source_listing_id")),
                        "error_type": type(exc).__name__,
                    },
                )
            else:
                synced += 1
        return {"synced": synced, "failed": failed}

    async def sync_all(self, limit: int | None = None) -> dict[str, int]:
        if not self.enabled:
            return {"synced": 0, "failed": 0}
        if self._repository is None:
            raise FirestoreSyncError("repository is required for sync_all")
        synced = 0
        failed = 0
        batch_size = 100
        offset = 0
        while limit is None or (synced + failed) < limit:
            rows = self._repository.list_listings_batch(limit=batch_size, offset=offset)
            if not rows:
                break
            if limit is not None:
                rows = rows[: max(0, limit - (synced + failed))]
            result = await self.sync_listings(rows)
            synced += result["synced"]
            failed += result["failed"]
            if len(rows) < batch_size:
                break
            offset += batch_size
        return {"synced": synced, "failed": failed}

    async def aclose(self) -> None:
        if self._owns_client:
            await self._client.aclose()
