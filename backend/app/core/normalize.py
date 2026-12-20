from __future__ import annotations

import hashlib
import html as html_lib
import json
import re
import unicodedata
from typing import Any, Iterable
from urllib.parse import parse_qsl, urlencode, urljoin, urlsplit, urlunsplit

_TRACKING_QUERY_KEYS = {
    "gclid",
    "fbclid",
    "msclkid",
    "dclid",
    "yclid",
    "mc_cid",
    "mc_eid",
    "ref",
    "referrer",
    "referer",
    "correlationid",
    "correlation_id",
    "trackingid",
    "tracking_id",
    "source",
}

_SPACE_CHARS = "\u00a0\u202f\u2007\u2009\u200a"

_YEAR_RE = re.compile(r"\b(19[5-9]\d|20[0-3]\d)\b")
_DATE_MY_RE = re.compile(r"\b(0?[1-9]|1[0-2])[/-](19[5-9]\d|20[0-3]\d)\b")
_DATE_YMD_RE = re.compile(r"\b(19[5-9]\d|20[0-3]\d)[/-](0?[1-9]|1[0-2])")
_INT_RE = re.compile(r"[-+]?\d+")


def clean_text(value: Any) -> str:
    if value is None:
        return ""
    if isinstance(value, (dict, list, tuple, set)):
        if isinstance(value, dict):
            for key in ("text", "description", "value", "content", "name", "title", "summary"):
                if key in value and value[key] is not None:
                    value = value[key]
                    break
            else:
                value = " "
        elif isinstance(value, (list, tuple, set)):
            value = " ".join(clean_text(v) for v in value if v is not None)
    if isinstance(value, (dict, list, tuple, set)):
        return ""
    text = html_lib.unescape(str(value))
    for ch in _SPACE_CHARS:
        text = text.replace(ch, " ")
    return re.sub(r"\s+", " ", text).strip()


def strip_accents(value: str) -> str:
    normalized = unicodedata.normalize("NFKD", value)
    return "".join(c for c in normalized if not unicodedata.combining(c))


def parse_price(raw: Any) -> float | None:
    if raw is None:
        return None
    if isinstance(raw, (int, float)):
        return float(raw) if raw >= 0 else None
    text = clean_text(raw).lower()
    if not text:
        return None
    no_price_markers = (
        "sur demande",
        "prix à voir",
        "prix a voir",
        "op aanvraag",
        "auf anfrage",
        "price on request",
        "n/a",
    )
    if any(marker in text for marker in no_price_markers):
        return None
    # Keep digits and separators only; drop currency letters and symbols.
    candidate = re.sub(r"[^\d.,\s]", "", text)
    candidate = re.sub(r"\s+", "", candidate).strip(".,")
    if not candidate or not any(c.isdigit() for c in candidate):
        return None

    has_dot = "." in candidate
    has_comma = "," in candidate
    try:
        if has_dot and has_comma:
            if candidate.rfind(",") > candidate.rfind("."):
                candidate = candidate.replace(".", "").replace(",", ".")
            else:
                candidate = candidate.replace(",", "")
        elif has_comma:
            if candidate.count(",") > 1 or len(candidate.split(",")[-1]) == 3:
                candidate = candidate.replace(",", "")
            else:
                candidate = candidate.replace(",", ".")
        elif has_dot:
            if candidate.count(".") > 1 or len(candidate.split(".")[-1]) == 3:
                candidate = candidate.replace(".", "")
        return float(candidate)
    except ValueError:
        return None


def parse_int(raw: Any) -> int | None:
    if raw is None or isinstance(raw, bool):
        return None
    if isinstance(raw, int):
        return raw
    if isinstance(raw, float):
        return int(raw)
    text = clean_text(raw)
    if not text:
        return None
    match = _INT_RE.search(text.replace(" ", "").replace(".", "").replace(",", ""))
    if not match:
        return None
    try:
        return int(match.group(0))
    except ValueError:
        return None


def parse_mileage_km(raw: Any) -> int | None:
    if raw is None or isinstance(raw, bool):
        return None
    value: int | None
    if isinstance(raw, (int, float)):
        value = int(raw)
    else:
        text = clean_text(raw).lower()
        if not text or any(word in text for word in ("unbekannt", "inconnu", "onbekend", "n/a")):
            return None
        match = re.search(
            r"(?<![\d.,])(\d{1,3}(?:[ .]\d{3})+|\d+)\s*(?:km|kilom[eè]tres?|kilometer)\b",
            text,
        )
        if match:
            number = re.sub(r"[^\d]", "", match.group(1))
            value = int(number) if number else None
        else:
            digits = re.sub(r"[^\d]", "", text)
            value = int(digits) if digits else None
    if value is None or value < 0 or value > 2_000_000:
        return None
    return value


def parse_year(raw: Any) -> int | None:
    if raw is None or isinstance(raw, bool):
        return None
    if isinstance(raw, (int, float)):
        year = int(raw)
        return year if 1950 <= year <= 2039 else None
    text = clean_text(raw)
    if not text:
        return None
    for pattern in (_DATE_MY_RE, _DATE_YMD_RE, _YEAR_RE):
        match = pattern.search(text)
        if match:
            year = int(match.group(2) if pattern is _DATE_MY_RE else match.group(1))
            if 1950 <= year <= 2039:
                return year
    return None


def canonical_fuel(raw: Any) -> str:
    text = clean_text(raw)
    if not text:
        return ""
    low = strip_accents(text.lower())
    if any(k in low for k in ("hybrid", "hybride", "plugin", "phev")):
        return "Hybride"
    if any(k in low for k in ("electr", "elektro", "ev ")) or low in ("ev", "bev"):
        return "Électrique"
    if "diesel" in low or "dci" in low or "tdi" in low or "cdi" in low:
        return "Diesel"
    if any(k in low for k in ("essence", "benzine", "gasoline", "petrol", "benzin", "otto")):
        return "Essence"
    if re.search(r"\b(lpg|gpl|cng|gnv|erdgas)\b", low):
        return "GPL"
    return text[:40]


def canonical_gearbox(raw: Any) -> str:
    text = clean_text(raw)
    if not text:
        return ""
    low = strip_accents(text.lower())
    if any(k in low for k in ("manual", "manuelle", "handgeschakeld", "handschaltung", "schaltgetriebe", "manueel")):
        return "Manuelle"
    if any(k in low for k in ("auto", "dsg", "s-tronic", "steptronic", "pdk", "cvt", "dct")):
        if "manu" not in low:
            return "Automatique"
    return text[:40]


def parse_power_hp(raw: Any) -> int | None:
    if raw is None or isinstance(raw, bool):
        return None
    if isinstance(raw, (int, float)):
        value = int(raw)
        return value if 0 < value <= 2500 else None
    text = clean_text(raw)
    if not text:
        return None
    match = re.search(r"(\d{2,4})\s*(?:ch|cv|hp|pk|ps)\b", text, re.I)
    if not match:
        match = re.search(r"(\d{2,4})", text)
    if not match:
        return None
    value = int(match.group(1))
    return value if 0 < value <= 2500 else None


def parse_small_count(raw: Any, *, min_value: int = 1, max_value: int = 12) -> int | None:
    value = parse_int(raw)
    if value is None or value < min_value or value > max_value:
        return None
    return value


def canonical_seller_type(raw: Any) -> str:
    """Normalise to the Kotlin SellerType values: PRIVATE, DEALER or UNKNOWN."""
    low = strip_accents(clean_text(raw).lower())
    if not low:
        return "UNKNOWN"
    if any(key in low for key in ("private", "particulier", "prive", "privado", "particolare")):
        return "PRIVATE"
    if any(key in low for key in ("dealer", "garage", "professionnel", "commercial", "handelaar", "handler", "concession")):
        return "DEALER"
    if low in {"pro", "professional", "profi", "commercant"}:
        return "DEALER"
    return "UNKNOWN"


def unique_strings(values: Iterable[Any], *, limit: int = 40) -> list[str]:
    result: list[str] = []
    seen: set[str] = set()
    for value in values:
        cleaned = clean_text(value)
        if not cleaned:
            continue
        key = cleaned.lower()
        if key in seen:
            continue
        seen.add(key)
        result.append(cleaned)
        if len(result) >= limit:
            break
    return result


def parse_equipment(raw: Any) -> list[str]:
    if raw is None:
        return []
    if isinstance(raw, (list, tuple, set)):
        parts: list[Any] = list(raw)
    else:
        parts = re.split(r"[,;|]", clean_text(raw))
    return unique_strings(parts)


def derive_version(title: str, brand: str = "", model: str = "", explicit: str = "") -> str:
    """Return the trim/version without repeating brand and model."""
    given = clean_text(explicit)
    if given:
        return given[:120]
    cleaned_title = clean_text(title)
    remainder = cleaned_title
    for part in (brand, model):
        prefix = clean_text(part)
        if prefix and remainder.lower().startswith(prefix.lower()):
            remainder = remainder[len(prefix):].lstrip(" -–—:|/")
    if not remainder or remainder.lower() == cleaned_title.lower():
        return ""
    return remainder[:120]


def absolute_url(base_url: str, href: Any) -> str:
    value = clean_text(href)
    if not value:
        return ""
    if value.startswith("//"):
        return "https:" + value
    return urljoin(base_url, value)


def extract_trailing_id(href: str) -> str:
    match = re.search(r"(\d+)(?:[/?#].*)?$", href.strip())
    return match.group(1) if match else ""


def content_fingerprint(
    brand: str = "",
    model: str = "",
    year: int | None = None,
    mileage_km: int | None = None,
    title: str = "",
) -> str:
    parts = [
        clean_text(brand).lower(),
        clean_text(model).lower(),
        str(year or ""),
        str(mileage_km or ""),
    ]
    if not any(parts[:2]):
        parts.append(clean_text(title).lower())
    raw = "|".join(parts)
    return hashlib.sha256(raw.encode("utf-8")).hexdigest()[:32]


def canonical_url(url: str) -> str:
    """Canonical form used for URL deduplication across captures."""
    raw = clean_text(url)
    if not raw:
        return ""
    if raw.startswith("//"):
        raw = "https:" + raw
    try:
        parts = urlsplit(raw)
    except ValueError:
        return raw
    if not parts.scheme or not parts.netloc:
        return raw
    scheme = "https" if parts.scheme.lower() in {"http", "https"} else parts.scheme.lower()
    host = (parts.hostname or "").lower()
    if host.startswith("www."):
        host = host[4:]
    if not host:
        return raw
    netloc = host
    try:
        port = parts.port
    except ValueError:
        port = None
    if port and not ((scheme == "https" and port == 443) or (scheme == "http" and port == 80)):
        netloc = f"{host}:{port}"
    path = re.sub(r"/{2,}", "/", parts.path or "/")
    if len(path) > 1:
        path = path.rstrip("/")
    query_pairs: list[tuple[str, str]] = []
    for key, value in parse_qsl(parts.query, keep_blank_values=True):
        low = key.lower()
        if low.startswith("utm_") or low in _TRACKING_QUERY_KEYS:
            continue
        query_pairs.append((key, value))
    query_pairs.sort()
    query = urlencode(query_pairs, doseq=True)
    return urlunsplit((scheme, netloc, path, query, ""))


# Search/index pages. A listing URL that falls back to one of these pages must never be used
# to merge listings: every result on the page shares the same URL.
_SEARCH_PAGE_PATTERNS = (
    re.compile(r"^/(?:[a-z]{2}/)?lst/?$", re.I),
    re.compile(r"^/fahrzeuge/(?:search|searchresults)\.html$", re.I),
    re.compile(r"^/l/[^/]+(?:/p/\d+)?/?$", re.I),
    re.compile(r"^/(?:fr|nl|en)/offres/voitures-occasion/?$", re.I),
    re.compile(r"^/auto/occasion(?:/pagina-\d+)?/?$", re.I),
    re.compile(r"^/aanbod/?$", re.I),
)


def is_search_page_url(url: str) -> bool:
    """True when *url* is a search/index page rather than a listing detail page."""
    raw = clean_text(url)
    if not raw:
        return False
    if raw.startswith("//"):
        raw = "https:" + raw
    try:
        path = urlsplit(raw).path or ""
    except ValueError:
        return False
    return any(pattern.match(path) for pattern in _SEARCH_PAGE_PATTERNS)


def dedup_hash(
    *,
    title: str,
    price: float | None,
    mileage_km: int | None,
    year: int | None,
) -> str:
    """Hash of normalised title + price + mileage + year for cross-source deduplication."""
    title_norm = strip_accents(clean_text(title).lower())
    price_norm = f"{float(price):.2f}" if price is not None else ""
    raw = "|".join((title_norm, price_norm, str(mileage_km or ""), str(year or "")))
    return hashlib.sha256(raw.encode("utf-8")).hexdigest()[:32]


def matches_query(listing_fields: dict[str, Any], query: str) -> bool:
    tokens = [t for t in re.split(r"\s+", strip_accents(clean_text(query).lower())) if t]
    if not tokens:
        return True
    haystack = strip_accents(
        " ".join(
            str(listing_fields.get(key) or "")
            for key in ("title", "brand", "model", "description", "fuel", "gearbox", "location", "body_type")
        ).lower()
    )
    return all(token in haystack for token in tokens)


def json_ld_nodes(html: str) -> list[dict[str, Any]]:
    nodes: list[dict[str, Any]] = []
    for match in re.finditer(
        r'<script[^>]+type=["\']application/ld\+json["\'][^>]*>(.*?)</script>',
        html,
        re.S | re.I,
    ):
        try:
            payload = json.loads(match.group(1).strip())
        except (ValueError, TypeError):
            continue
        stack: list[Any] = [payload]
        while stack:
            item = stack.pop(0)
            if isinstance(item, list):
                stack.extend(item)
            elif isinstance(item, dict):
                graph = item.get("@graph")
                if isinstance(graph, list):
                    stack.extend(graph)
                nodes.append(item)
    return nodes


def next_data(html: str) -> dict[str, Any] | None:
    match = re.search(
        r'<script[^>]+id=["\']__NEXT_DATA__["\'][^>]*>(.*?)</script>',
        html,
        re.S | re.I,
    )
    if not match:
        return None
    try:
        payload = json.loads(match.group(1).strip())
    except (ValueError, TypeError):
        return None
    return payload if isinstance(payload, dict) else None


def find_first_list(payload: Any, keys: Iterable[str], max_depth: int = 8) -> list[Any]:
    """Depth-first search for the first non-empty list stored under one of *keys*."""
    key_set = set(keys)
    stack: list[tuple[Any, int]] = [(payload, 0)]
    while stack:
        item, depth = stack.pop(0)
        if depth > max_depth:
            continue
        if isinstance(item, dict):
            for key, value in item.items():
                if key in key_set and isinstance(value, list) and value:
                    return value
            for value in item.values():
                if isinstance(value, (dict, list)):
                    stack.append((value, depth + 1))
        elif isinstance(item, list):
            for value in item:
                if isinstance(value, (dict, list)):
                    stack.append((value, depth + 1))
    return []
