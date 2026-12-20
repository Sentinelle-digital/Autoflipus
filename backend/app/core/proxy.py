from __future__ import annotations

from urllib.parse import urlsplit, urlunsplit


def normalize_proxy_url(raw: str) -> str:
    """Validate and normalise AUTOFLIP_PROXY_URL. Empty value means direct connection."""
    value = (raw or "").strip()
    if not value:
        return ""
    candidate = value if "://" in value else f"http://{value}"
    try:
        parts = urlsplit(candidate)
        _ = parts.port
    except ValueError as exc:
        raise ValueError("AUTOFLIP_PROXY_URL is not a valid proxy URL") from exc
    if parts.scheme.lower() not in {"http", "https"} or not parts.hostname:
        raise ValueError("AUTOFLIP_PROXY_URL must use http:// or https:// and include a host")
    return urlunsplit((parts.scheme.lower(), parts.netloc, parts.path or "", parts.query, ""))
