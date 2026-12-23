"""Facebook Marketplace and public Facebook groups through Apify's official scrapers.

The backend never logs into Facebook: Apify runs its own actors
(``apify/facebook-marketplace-scraper`` and ``apify/facebook-groups-scraper``, public data
only) and returns a JSON dataset. These adapters only build the actor input, call the Apify
API with the owner's token (``AUTOFLIP_APIFY_TOKEN``) and turn the items into listings.
"""

from __future__ import annotations

import json
import re
from typing import Any

import httpx

from ..core.errors import FetchBlocked, FetchFailed
from ..core.normalize import canonical_gearbox, clean_text, parse_price, parse_year, strip_accents, unique_strings
from ..models import Listing, ParseResult
from .base import SourceAdapter

APIFY_RUN_URL = "https://api.apify.com/v2/acts/{actor}/run-sync-get-dataset-items"
MARKETPLACE_ACTOR = "apify~facebook-marketplace-scraper"
GROUPS_ACTOR = "apify~facebook-groups-scraper"

# Marketplace "vehicles" pages of the main cities of each market. Override with
# AUTOFLIP_APIFY_MARKETPLACE_URLS ("BE|https://www.facebook.com/marketplace/...").
DEFAULT_MARKETPLACE_CITIES: dict[str, tuple[str, ...]] = {
    "BE": ("brussels", "antwerp", "liege", "ghent", "charleroi"),
    "NL": ("amsterdam", "rotterdam", "thehague", "utrecht"),
    "LU": ("luxembourg",),
    "FR": ("paris", "lille", "lyon", "marseille"),
    "DE": ("berlin", "cologne", "hamburg", "munich"),
    "ES": ("madrid", "barcelona"),
}

_MULTI_WORD_BRANDS = (
    "alfa romeo", "aston martin", "land rover", "range rover", "mercedes-benz", "mercedes benz",
    "rolls-royce", "lynk & co",
)
_BRANDS = (
    "abarth", "alpine", "audi", "bentley", "bmw", "byd", "chevrolet", "chrysler", "citroen", "citroën", "cupra",
    "dacia", "dodge", "ds", "ferrari", "fiat", "ford", "honda", "hyundai", "infiniti", "iveco", "jaguar", "jeep",
    "kia", "lamborghini", "lancia", "lexus", "maserati", "mazda", "mercedes", "mg", "mini", "mitsubishi", "nissan",
    "opel", "peugeot", "polestar", "porsche", "renault", "saab", "seat", "skoda", "škoda", "smart", "ssangyong",
    "subaru", "suzuki", "tesla", "toyota", "volkswagen", "vw", "volvo", "yamaha", "kawasaki", "ducati", "ktm",
    "triumph", "piaggio", "vespa", "man", "daf", "scania",
)
_BRAND_LABELS = {
    "vw": "Volkswagen", "mercedes": "Mercedes-Benz", "mercedes benz": "Mercedes-Benz", "citroen": "Citroën",
    "skoda": "Škoda", "range rover": "Land Rover", "bmw": "BMW", "ds": "DS", "mg": "MG", "byd": "BYD",
    "ktm": "KTM", "man": "MAN", "daf": "DAF", "mini": "MINI",
}
_KM_RE = re.compile(
    r"(?<![\d.,])(\d{1,3}(?:[ .,]\d{3})+|\d+(?:[.,]\d+)?)\s*(k|mil|mille|dkm)?\s*(km|kms|kilom[eè]tres?|kilometers?|miles|mi)\b",
    re.I,
)
_PRICE_IN_TEXT_RE = re.compile(
    r"(?:prix|price|prijs|vraagprijs|preis|precio)\s*[:=-]?\s*(?:€|eur\w*)?\s*(\d{1,3}(?:[ .,]\d{3})+|\d{3,7})"
    r"|(\d{1,3}(?:[ .,]\d{3})+|\d{3,7})\s*(?:€|eur\b|euros?)"
    r"|€\s*(\d{1,3}(?:[ .,]\d{3})+|\d{3,7})",
    re.I,
)


def _deep_text(value: Any) -> str:
    if isinstance(value, dict):
        return clean_text(value.get("text") or value.get("value") or "")
    return clean_text(value)


def parse_km_text(text: str) -> int | None:
    """"150K km", "150.000 km", "93 000 miles", "150dkm" → km."""
    match = _KM_RE.search(clean_text(text).replace("\u202f", " ").replace("\xa0", " "))
    if not match:
        return None
    number, multiplier, unit = match.group(1), (match.group(2) or "").lower(), match.group(3).lower()
    if multiplier in {"k", "mil", "mille", "dkm"}:
        value = float(number.replace(",", ".")) * 1000
    else:
        value = float(re.sub(r"[^\d]", "", number) or 0)
    if unit in {"miles", "mi"}:
        value *= 1.609
    km = int(value)
    return km if 0 < km <= 2_000_000 else None


def split_brand_model(title: str) -> tuple[str, str]:
    """"2016 BMW 3 Series 320d" → ("BMW", "3 Series"); first brand named in the text."""
    words = [w.strip(".,:;!?()[]|/*-") for w in clean_text(title).split()]
    words = [w for w in words if w]
    keys = [strip_accents(w.lower()) for w in words]

    def model_after(index: int) -> str:
        rest = []
        for word in words[index:index + 4]:
            if re.fullmatch(r"(?:19|20)\d{2}|\d[\d.,]*(?:km|€)?|€|km", word.lower()):
                break
            rest.append(word)
        return " ".join(rest[:2])

    for index, key in enumerate(keys):
        pair = f"{key} {keys[index + 1]}" if index + 1 < len(keys) else ""
        if pair in {strip_accents(b) for b in _MULTI_WORD_BRANDS}:
            return _BRAND_LABELS.get(pair, words[index].capitalize() + " " + words[index + 1].capitalize()), model_after(index + 2)
        if key in _BRANDS:
            return _BRAND_LABELS.get(key, words[index].capitalize()), model_after(index + 1)
    return "", ""


def fuel_from_text(text: str) -> str:
    low = strip_accents(clean_text(text).lower())
    if any(k in low for k in ("hybrid", "hybride", "phev")):
        return "Hybride"
    if any(k in low for k in ("electrique", "electric", "elektrisch", "elektro")):
        return "Électrique"
    if re.search(r"\b(diesel|tdi|hdi|dci|cdi|crdi|\d{3}d)\b", low):
        return "Diesel"
    if re.search(r"\b(essence|benzine|benzin|petrol|gasoline|tsi|tfsi|puretech|tce)\b", low):
        return "Essence"
    if re.search(r"\b(lpg|gpl|cng)\b", low):
        return "GPL"
    return ""


def gearbox_from_text(text: str) -> str:
    low = strip_accents(clean_text(text).lower())
    if re.search(r"\b(automatique|automatic|automaat|automatik|boite auto|dsg|bva|s-?tronic|pdk|cvt|edc)\b", low):
        return "Automatique"
    if re.search(r"\b(manuelle|manual|manuel|handgeschakeld|schaltgetriebe|bvm)\b", low):
        return "Manuelle"
    return ""


def price_from_text(text: str) -> float | None:
    for match in _PRICE_IN_TEXT_RE.finditer(clean_text(text).replace("\u202f", " ").replace("\xa0", " ")):
        raw = next(group for group in match.groups() if group)
        after = text[match.end():match.end() + 4].lower()
        if after.strip().startswith("km"):
            continue
        value = parse_price(raw)
        if value and 300 <= value <= 5_000_000:
            return value
    return None


def parse_country_urls(raw: str) -> dict[str, list[str]]:
    """"BE|https://…, NL|https://…" (comma or newline separated) → {"BE": [...], "NL": [...]}."""
    result: dict[str, list[str]] = {}
    for part in re.split(r"[\n,;]+", raw or ""):
        part = part.strip()
        if not part:
            continue
        country, _, url = part.partition("|")
        if not url:
            country, url = "BE", country
        url = url.strip()
        if url.startswith("https://"):
            result.setdefault(country.strip().upper() or "BE", []).append(url)
    return result


class _ApifyAdapter(SourceAdapter):
    """Common Apify call: the "page" downloaded is the JSON dataset of one actor run."""

    actor: str = ""
    min_interval_seconds = 1800.0
    uses_remote_fetch = True

    def __init__(self, token: str = "", results_limit: int = 30, timeout_seconds: float = 240.0):
        self._token = (token or "").strip()
        self._results_limit = max(1, min(int(results_limit), 200))
        self._timeout = timeout_seconds
        if not self._token:
            self.availability = "not_configured"
            self.access_note = "Ajoute AUTOFLIP_APIFY_TOKEN (clé API Apify) pour activer cette source."

    @property
    def configured(self) -> bool:
        return bool(self._token)

    def actor_input(self, country: str) -> dict[str, Any]:
        raise NotImplementedError

    async def fetch_remote(self, url: str, country: str) -> str:
        """Runs the actor synchronously and returns the dataset items as JSON text."""
        if not self._token:
            raise FetchBlocked(self.name, url, 0, "Apify token missing (AUTOFLIP_APIFY_TOKEN)")
        payload = self.actor_input(country)
        if not payload.get("startUrls"):
            return "[]"
        endpoint = APIFY_RUN_URL.format(actor=self.actor)
        try:
            async with httpx.AsyncClient(timeout=self._timeout) as client:
                response = await client.post(
                    endpoint,
                    params={"format": "json", "clean": "true"},
                    headers={"Authorization": f"Bearer {self._token}"},
                    json=payload,
                )
        except httpx.HTTPError as exc:
            raise FetchFailed(self.name, url, f"Apify unreachable ({type(exc).__name__})") from exc
        if response.status_code in (401, 402, 403):
            raise FetchBlocked(self.name, url, response.status_code, "Apify refused the run (token or credit)")
        if response.status_code >= 400:
            raise FetchFailed(self.name, url, f"Apify HTTP {response.status_code}")
        return response.text

    @staticmethod
    def _items(payload: str) -> list[dict[str, Any]]:
        try:
            data = json.loads(payload or "[]")
        except json.JSONDecodeError:
            return []
        return [item for item in data if isinstance(item, dict)] if isinstance(data, list) else []


class FacebookMarketplaceApifyAdapter(_ApifyAdapter):
    name = "facebook_marketplace"
    countries = ("BE", "NL", "LU", "FR", "DE", "ES")
    default_country = "BE"
    site_url = "https://www.facebook.com/marketplace"
    actor = MARKETPLACE_ACTOR

    def __init__(self, token: str = "", results_limit: int = 30, timeout_seconds: float = 240.0, urls: str = ""):
        super().__init__(token, results_limit, timeout_seconds)
        self._custom_urls = parse_country_urls(urls)

    def start_urls(self, country: str) -> list[str]:
        code = country.upper()
        if code in self._custom_urls:
            return self._custom_urls[code]
        return [f"https://www.facebook.com/marketplace/{city}/vehicles" for city in DEFAULT_MARKETPLACE_CITIES.get(code, ())]

    def build_search_url(self, country: str, page: int = 1) -> str:
        urls = self.start_urls(country)
        return urls[0] if urls else self.site_url

    def actor_input(self, country: str) -> dict[str, Any]:
        return {
            "startUrls": [{"url": url} for url in self.start_urls(country)],
            "resultsLimit": self._results_limit,
            "includeListingDetails": False,
        }

    def parse_search_page(self, html: str, url: str, country: str) -> ParseResult:
        listings: list[Listing] = []
        for item in self._items(html):
            listing = self.listing_from_item(item, country)
            if listing is not None:
                listings.append(listing)
        return ParseResult(listings=listings, has_next=False)

    def listing_from_item(self, item: dict[str, Any], country: str) -> Listing | None:
        if item.get("is_sold") or item.get("is_hidden") or item.get("is_live") is False:
            return None
        listing_id = clean_text(item.get("id"))
        listing_url = clean_text(item.get("listingUrl")) or (
            f"https://www.facebook.com/marketplace/item/{listing_id}/" if listing_id else ""
        )
        title = clean_text(item.get("custom_title")) or clean_text(item.get("marketplace_listing_title"))
        if not listing_id or not listing_url or not title:
            return None
        subtitles = " ".join(
            _deep_text(sub.get("subtitle") if isinstance(sub, dict) else sub)
            for sub in (item.get("custom_sub_titles_with_rendering_flags") or [])
        )
        description = _deep_text(item.get("redacted_description")) or _deep_text(item.get("description"))
        text = f"{title} {subtitles} {description}"
        price_info = item.get("listing_price") or {}
        price = parse_price(price_info.get("amount")) if isinstance(price_info, dict) else None
        if price is None and isinstance(price_info, dict):
            price = parse_price(price_info.get("formatted_amount"))
        currency = clean_text(price_info.get("currency")) if isinstance(price_info, dict) else ""
        geo = ((item.get("location") or {}).get("reverse_geocode") or {}) if isinstance(item.get("location"), dict) else {}
        location = ", ".join(part for part in (clean_text(geo.get("city")), clean_text(geo.get("state"))) if part)
        photo = item.get("primary_listing_photo") or {}
        image = clean_text(((photo.get("image") or {}).get("uri")) or photo.get("photo_image_url")) if isinstance(photo, dict) else ""
        seller = item.get("marketplace_listing_seller") or {}
        brand, model = split_brand_model(title)
        return Listing(
            source=self.name,
            source_listing_id=listing_id,
            country=country,
            url=listing_url,
            title=title,
            brand=brand,
            model=model,
            year=parse_year(title),
            mileage_km=parse_km_text(subtitles) or parse_km_text(description),
            price=price,
            currency=(currency or "EUR").upper()[:3],
            fuel=fuel_from_text(text),
            gearbox=gearbox_from_text(text),
            location=location,
            seller_type="PRIVATE",
            seller_name=clean_text(seller.get("name")) if isinstance(seller, dict) else "",
            image_url=image,
            images=unique_strings([image]) if image else [],
            description=description[:2000],
            extra={"provider": "apify", "network": "FACEBOOK_MARKETPLACE"},
        )


class FacebookGroupsApifyAdapter(_ApifyAdapter):
    name = "facebook_groups"
    countries = ("BE", "NL", "LU", "FR", "DE", "ES")
    default_country = "BE"
    site_url = "https://www.facebook.com/groups"
    actor = GROUPS_ACTOR

    def __init__(self, token: str = "", results_limit: int = 30, timeout_seconds: float = 240.0, urls: str = ""):
        super().__init__(token, results_limit, timeout_seconds)
        self._groups = parse_country_urls(urls)
        if self.configured and not self._groups:
            self.availability = "not_configured"
            self.access_note = "Ajoute des groupes publics dans AUTOFLIP_APIFY_GROUP_URLS (\"BE|https://www.facebook.com/groups/…\")."

    def start_urls(self, country: str) -> list[str]:
        return self._groups.get(country.upper(), [])

    def supports(self, country: str) -> bool:
        return bool(self.start_urls(country)) and super().supports(country)

    def build_search_url(self, country: str, page: int = 1) -> str:
        urls = self.start_urls(country)
        return urls[0] if urls else self.site_url

    def actor_input(self, country: str) -> dict[str, Any]:
        return {
            "startUrls": [{"url": url} for url in self.start_urls(country)],
            "resultsLimit": self._results_limit,
            "viewOption": "CHRONOLOGICAL",
            "onlyPostsNewerThan": "7 days",
        }

    def parse_search_page(self, html: str, url: str, country: str) -> ParseResult:
        listings: list[Listing] = []
        for item in self._items(html):
            listing = self.listing_from_post(item, country)
            if listing is not None:
                listings.append(listing)
        return ParseResult(listings=listings, has_next=False)

    def listing_from_post(self, post: dict[str, Any], country: str) -> Listing | None:
        post_id = clean_text(post.get("id")) or clean_text(post.get("legacyId"))
        post_url = clean_text(post.get("url"))
        text = clean_text(post.get("text"))
        title = clean_text(post.get("title"))
        if not post_id or not post_url.startswith("http"):
            return None
        full_text = f"{title} {text}".strip()
        price = parse_price(post.get("price")) if post.get("price") else None
        if price is not None and not (300 <= price <= 5_000_000):
            price = None
        price = price or price_from_text(full_text)
        year = parse_year(full_text)
        km = parse_km_text(full_text)
        brand, model = split_brand_model(title or full_text[:120])
        if not brand:
            brand, model = split_brand_model(full_text)
        # Keep vehicle ads only: a price with a brand, or a brand with year and km.
        if not ((price and brand) or (brand and year and km)):
            return None
        first_line = next((line.strip() for line in (post.get("text") or "").splitlines() if line.strip()), "")
        display_title = title or (f"{brand} {model}".strip() if brand else first_line)[:120]
        images = []
        for attachment in post.get("attachments") or []:
            if isinstance(attachment, dict):
                uri = clean_text(attachment.get("thumbnail") or ((attachment.get("image") or {}).get("uri") if isinstance(attachment.get("image"), dict) else ""))
                if uri.startswith("http"):
                    images.append(uri)
        user = post.get("user") or {}
        group_url = clean_text(post.get("facebookUrl"))
        return Listing(
            source=self.name,
            source_listing_id=post_id,
            country=country,
            url=post_url,
            title=display_title or f"{brand} {model}".strip(),
            brand=brand,
            model=model,
            year=year,
            mileage_km=km,
            price=price,
            fuel=fuel_from_text(full_text),
            gearbox=canonical_gearbox(gearbox_from_text(full_text)),
            location=clean_text(post.get("location")),
            seller_type="UNKNOWN",
            seller_name=clean_text(user.get("name")) if isinstance(user, dict) else "",
            image_url=images[0] if images else "",
            images=unique_strings(images, limit=10),
            description=text[:2000],
            published_label=clean_text(post.get("time")),
            extra={"provider": "apify", "network": "FACEBOOK_GROUPE", "group_url": group_url},
        )
