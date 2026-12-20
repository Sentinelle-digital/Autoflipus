from __future__ import annotations

from typing import Any
from urllib.parse import urlsplit

from ..core.normalize import canonical_seller_type, clean_text, unique_strings


def _source_domain(url: str) -> str:
    if not url:
        return ""
    try:
        host = (urlsplit(url).hostname or "").lower()
    except ValueError:
        return ""
    return host[4:] if host.startswith("www.") else host


def serialize_listing(item: dict[str, Any]) -> dict[str, Any]:
    """Public API shape aligned with the Android Kotlin models (camelCase fields).

    v1 snake_case keys are kept alongside for backward compatibility with existing clients.
    """
    source = clean_text(item.get("source"))
    source_id = clean_text(item.get("source_listing_id"))
    url = clean_text(item.get("url"))
    description = clean_text(item.get("description"))
    images = unique_strings(item.get("images") or [])
    image_url = clean_text(item.get("image_url")) or (images[0] if images else "")
    if image_url and image_url not in images:
        images.insert(0, image_url)
    extra = item.get("extra") if isinstance(item.get("extra"), dict) else {}
    seller_type_raw = clean_text(item.get("seller_type"))
    price = item.get("price")
    price_value = float(price) if price is not None else None
    is_active = bool(item.get("is_active"))
    country = clean_text(item.get("country"))

    return {
        # Canonical camelCase API (Android alignment)
        "id": f"{source}:{source_id}" if source else source_id,
        "title": clean_text(item.get("title")),
        "brand": clean_text(item.get("brand")),
        "model": clean_text(item.get("model")),
        "version": clean_text(item.get("version")),
        "year": int(item.get("year") or 0),
        "mileageKm": int(item.get("mileage_km") or 0),
        "price": price_value,
        "askingPrice": price_value if price_value is not None else 0.0,
        "currency": clean_text(item.get("currency")) or "EUR",
        "fuel": clean_text(item.get("fuel")),
        "powerHp": int(item.get("power_hp") or 0),
        "gearbox": clean_text(item.get("gearbox")),
        "bodyType": clean_text(item.get("body_type")),
        "doors": int(item.get("doors") or 0),
        "seats": int(item.get("seats") or 0),
        "equipment": unique_strings(item.get("equipment") or []),
        "location": clean_text(item.get("location")),
        "country": country,
        "originCountry": country,
        "sellerType": canonical_seller_type(seller_type_raw),
        "sellerName": clean_text(item.get("seller_name")),
        "sellerPhone": clean_text(item.get("seller_phone")),
        "url": url,
        "listingUrl": url,
        "imageUrl": image_url,
        "images": images,
        "summary": description,
        "description": description,
        "publishedLabel": clean_text(item.get("published_label")),
        "firstSeen": item.get("first_seen_at"),
        "lastSeen": item.get("last_seen_at"),
        "isActive": is_active,
        "fingerprint": clean_text(item.get("fingerprint")),
        "canonicalUrl": clean_text(item.get("canonical_url")),
        "dedupHash": clean_text(item.get("dedup_hash")),
        "extra": extra,
        "source": source,
        "sourceId": source_id,
        "sourcePlatform": source,
        "sourceDomain": _source_domain(url),
        # v1 snake_case compatibility aliases (deprecated for Android clients)
        "source_listing_id": source_id,
        "mileage_km": item.get("mileage_km"),
        "power_hp": item.get("power_hp"),
        "body_type": clean_text(item.get("body_type")),
        "seller_type": seller_type_raw,
        "seller_name": clean_text(item.get("seller_name")),
        "seller_phone": clean_text(item.get("seller_phone")),
        "image_url": image_url,
        "published_label": clean_text(item.get("published_label")),
        "first_seen_at": item.get("first_seen_at"),
        "last_seen_at": item.get("last_seen_at"),
        "is_active": is_active,
        "canonical_url": clean_text(item.get("canonical_url")),
        "dedup_hash": clean_text(item.get("dedup_hash")),
    }
