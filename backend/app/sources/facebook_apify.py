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

APIFY_LIMITS_URL = "https://api.apify.com/v2/users/me/limits"

# One Marketplace "cars" page per market: Facebook already covers ~60 km around the city.
# Slugs checked on a real run (an ambiguous slug such as "antwerp" returns US adverts).
# Override with AUTOFLIP_APIFY_MARKETPLACE_URLS ("BE|https://www.facebook.com/marketplace/...").
DEFAULT_MARKETPLACE_CITIES: dict[str, tuple[str, ...]] = {
    "BE": ("brussels",),
    "NL": ("amsterdam",),
    "LU": ("luxembourg",),
    "FR": ("paris",),
    "DE": ("berlin",),
    "ES": ("madrid",),
}

# Model names that are enough to know the brand ("POLO", "Clio 4").
_MODEL_BRANDS = {
    "polo": "Volkswagen", "golf": "Volkswagen", "passat": "Volkswagen", "tiguan": "Volkswagen",
    "touran": "Volkswagen", "caddy": "Volkswagen", "transporter": "Volkswagen", "t-roc": "Volkswagen",
    "clio": "Renault", "megane": "Renault", "captur": "Renault", "twingo": "Renault", "kangoo": "Renault",
    "scenic": "Renault", "trafic": "Renault", "corsa": "Opel", "astra": "Opel", "insignia": "Opel",
    "zafira": "Opel", "mokka": "Opel", "vivaro": "Opel", "fiesta": "Ford", "focus": "Ford", "mondeo": "Ford",
    "kuga": "Ford", "transit": "Ford", "yaris": "Toyota", "aygo": "Toyota", "corolla": "Toyota",
    "auris": "Toyota", "rav4": "Toyota", "c-hr": "Toyota", "berlingo": "Citroën", "picasso": "Citroën",
    "qashqai": "Nissan", "juke": "Nissan", "micra": "Nissan", "sandero": "Dacia", "duster": "Dacia",
    "logan": "Dacia", "octavia": "Škoda", "fabia": "Škoda", "superb": "Škoda", "ibiza": "Seat",
    "leon": "Seat", "tucson": "Hyundai", "i10": "Hyundai", "i20": "Hyundai", "i30": "Hyundai",
    "sportage": "Kia", "picanto": "Kia", "ceed": "Kia", "panda": "Fiat", "punto": "Fiat",
    "ducato": "Fiat", "swift": "Suzuki", "vitara": "Suzuki", "sprinter": "Mercedes-Benz", "vito": "Mercedes-Benz",
    "cooper": "MINI", "countryman": "MINI", "model 3": "Tesla", "model y": "Tesla",
}
# International (+32 / 0032…) or national (04xx…) phone numbers, never "2016 150000".
_PHONE_RE = re.compile(
    r"(?:\+|\b00)\d{2}[\d .\-/]{6,}\d|\b0[1-9]\d{7,9}\b|\b0[1-9]\d{1,3}(?:[ ./-]\d{2,3}){3}\b|\b0[1-9]\d{2,3}/\d{5,7}\b"
)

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


_KM_LABEL_RE = re.compile(r"\b(?:km|kms|kilom[eé]trage|kilometerstand|mileage)\s*[:=]?\s*(\d{1,3}(?:[ .,]\d{3})+|\d{4,7})\b", re.I)


def parse_km_text(text: str) -> int | None:
    """"150K km", "150.000 km", "93 000 miles", "150dkm", "km 250000" → km."""
    normalized = clean_text(text).replace("\u202f", " ").replace("\xa0", " ")
    match = None
    for candidate in _KM_RE.finditer(normalized):
        number = candidate.group(1)
        # "bj 2012 km 250000": a bare year right before "km" is not the mileage.
        if not candidate.group(2) and re.fullmatch(r"(?:19[5-9]\d|20[0-3]\d)", number):
            continue
        match = candidate
        break
    if not match:
        labelled = _KM_LABEL_RE.search(normalized)
        if labelled:
            km = int(re.sub(r"[^\d]", "", labelled.group(1)) or 0)
            return km if 0 < km <= 2_000_000 else None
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
    for index, key in enumerate(keys):
        pair = f"{key} {keys[index + 1]}" if index + 1 < len(keys) else ""
        brand = _MODEL_BRANDS.get(pair) or (_MODEL_BRANDS.get(key) if not key.isdigit() else None)
        if brand:
            return brand, model_after(index)
    return "", ""


def clean_title(title: str) -> str:
    """Drops phone numbers and the " · " Facebook separator from an advert title."""
    text = _PHONE_RE.sub(" ", clean_text(title)).replace("·", " ")
    return re.sub(r"\s{2,}", " ", text).strip(" -|")


def _pick(item: dict[str, Any], *keys: str) -> Any:
    """Apify returns snake_case without details and camelCase with details."""
    for key in keys:
        value = item.get(key)
        if value not in (None, "", [], {}):
            return value
    return None


def fuel_from_text(text: str) -> str:
    low = strip_accents(clean_text(text).lower())
    if any(k in low for k in ("hybrid", "hybride", "phev")):
        return "Hybride"
    if any(k in low for k in ("electrique", "electric", "elektrisch", "elektro")):
        return "Électrique"
    if re.search(r"(?:\b|\d)(diesel|tdi|hdi|dci|cdi|cdti|crdi|bluehdi|\d{3}d)\b", low):
        return "Diesel"
    if re.search(r"(?:\b|\d)(essence|benzine|benzin|petrol|gasoline|tsi|tfsi|puretech|tce)\b", low):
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
    # Every result is billed: never more than one run every 6 hours per source.
    min_interval_seconds = 6 * 3600.0
    uses_remote_fetch = True

    def __init__(
        self,
        token: str = "",
        results_limit: int = 30,
        timeout_seconds: float = 240.0,
        monthly_budget_usd: float = 4.0,
    ):
        self._token = (token or "").strip()
        self._monthly_budget = max(0.0, float(monthly_budget_usd))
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
        headers = {"Authorization": f"Bearer {self._token}"}
        try:
            async with httpx.AsyncClient(timeout=self._timeout) as client:
                await self._check_budget(client, headers, url)
                response = await client.post(
                    endpoint,
                    params={"format": "json", "clean": "true"},
                    headers=headers,
                    json=payload,
                )
        except httpx.HTTPError as exc:
            raise FetchFailed(self.name, url, f"Apify unreachable ({type(exc).__name__})") from exc
        if response.status_code in (401, 402, 403):
            raise FetchBlocked(self.name, url, response.status_code, "Apify refused the run (token or credit)")
        if response.status_code >= 400:
            raise FetchFailed(self.name, url, f"Apify HTTP {response.status_code}")
        return response.text

    async def _check_budget(self, client: httpx.AsyncClient, headers: dict[str, str], url: str) -> None:
        """Stops before a run when this month's Apify spend reaches the budget (or the plan cap)."""
        response = await client.get(APIFY_LIMITS_URL, headers=headers)
        if response.status_code in (401, 403):
            raise FetchBlocked(self.name, url, response.status_code, "Apify refused the token")
        if response.status_code >= 400:
            return  # limits unavailable: the plan cap on Apify's side still applies
        data = (response.json() or {}).get("data") or {}
        used = float((data.get("current") or {}).get("monthlyUsageUsd") or 0.0)
        plan_cap = float((data.get("limits") or {}).get("maxMonthlyUsageUsd") or 0.0)
        ceiling = self._monthly_budget
        if plan_cap > 0:
            ceiling = min(ceiling, max(0.0, plan_cap - 0.25)) if ceiling > 0 else plan_cap - 0.25
        if ceiling > 0 and used >= ceiling:
            raise FetchBlocked(
                self.name, url, 402, f"Apify monthly budget reached ({used:.2f} $ of {ceiling:.2f} $)"
            )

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

    def __init__(
        self,
        token: str = "",
        results_limit: int = 30,
        timeout_seconds: float = 240.0,
        urls: str = "",
        monthly_budget_usd: float = 4.0,
        include_details: bool = True,
    ):
        super().__init__(token, results_limit, timeout_seconds, monthly_budget_usd)
        self._custom_urls = parse_country_urls(urls)
        self._include_details = include_details

    def start_urls(self, country: str) -> list[str]:
        code = country.upper()
        if code in self._custom_urls:
            return self._custom_urls[code]
        return [f"https://www.facebook.com/marketplace/{city}/cars" for city in DEFAULT_MARKETPLACE_CITIES.get(code, ())]

    def build_search_url(self, country: str, page: int = 1) -> str:
        urls = self.start_urls(country)
        return urls[0] if urls else self.site_url

    def actor_input(self, country: str) -> dict[str, Any]:
        return {
            "startUrls": [{"url": url} for url in self.start_urls(country)],
            "resultsLimit": self._results_limit,
            # Details add the description, the year and the mileage (worth the small extra cost).
            "includeListingDetails": self._include_details,
        }

    def parse_search_page(self, html: str, url: str, country: str) -> ParseResult:
        listings: list[Listing] = []
        for item in self._items(html):
            listing = self.listing_from_item(item, country)
            if listing is not None:
                listings.append(listing)
        return ParseResult(listings=listings, has_next=False)

    def listing_from_item(self, item: dict[str, Any], country: str) -> Listing | None:
        if _pick(item, "is_sold", "isSold") or _pick(item, "is_hidden", "isHidden"):
            return None
        if item.get("is_live", item.get("isLive")) is False:
            return None
        listing_id = clean_text(item.get("id"))
        listing_url = clean_text(_pick(item, "listingUrl", "itemUrl")) or (
            f"https://www.facebook.com/marketplace/item/{listing_id}/" if listing_id else ""
        )
        raw_title = clean_text(_pick(item, "custom_title", "customTitle", "marketplace_listing_title", "listingTitle"))
        title = clean_title(raw_title)
        if not listing_id or not listing_url or not title:
            return None
        location_info = item.get("location") if isinstance(item.get("location"), dict) else {}
        detailed = location_info.get("reverse_geocode_detailed") or {}
        found_country = clean_text(detailed.get("country_alpha_two")).upper()
        if found_country and found_country != country.upper():
            return None  # ambiguous city slug or a cross-border advert
        price_info = _pick(item, "listing_price", "listingPrice") or {}
        price_info = price_info if isinstance(price_info, dict) else {}
        currency = clean_text(price_info.get("currency")).upper()
        if currency and currency not in {"EUR", ""}:
            return None
        price = parse_price(price_info.get("amount")) or parse_price(price_info.get("formatted_amount"))
        subtitles = " ".join(
            _deep_text(sub.get("subtitle") if isinstance(sub, dict) else sub)
            for sub in (_pick(item, "custom_sub_titles_with_rendering_flags", "customSubTitlesWithRenderingFlags") or [])
        )
        description = _deep_text(_pick(item, "redacted_description", "description"))
        text = f"{title} {subtitles} {description}"
        brand, model = split_brand_model(title)
        if not brand:
            brand, model = split_brand_model(description[:300])
        # Keep cars only: a brand and a realistic price (drops tyres, rims, "cars 20 €").
        if not brand or not price or not (300 <= price <= 2_000_000):
            return None
        geo = location_info.get("reverse_geocode") or {}
        location = ", ".join(part for part in (clean_text(geo.get("city")), clean_text(geo.get("state"))) if part)
        location = location or _deep_text(item.get("locationText"))
        photo = _pick(item, "primary_listing_photo", "primaryListingPhoto") or {}
        image = ""
        if isinstance(photo, dict):
            image = clean_text(((photo.get("image") or {}).get("uri")) or photo.get("photo_image_url"))
        seller = item.get("marketplace_listing_seller") or {}
        return Listing(
            source=self.name,
            source_listing_id=listing_id,
            country=country,
            url=listing_url,
            title=title,
            brand=brand,
            model=model,
            year=parse_year(title) or parse_year(description),
            mileage_km=parse_km_text(subtitles) or parse_km_text(description),
            price=price,
            currency="EUR",
            fuel=fuel_from_text(text),
            gearbox=canonical_gearbox(gearbox_from_text(text)),
            location=location,
            seller_type="PRIVATE",
            seller_name=clean_text(seller.get("name")) if isinstance(seller, dict) else "",
            image_url=image,
            images=unique_strings([image]) if image else [],
            description=description[:2000],
            published_label=clean_text(item.get("timestamp")),
            extra={"provider": "apify", "network": "FACEBOOK_MARKETPLACE"},
        )


class FacebookGroupsApifyAdapter(_ApifyAdapter):
    name = "facebook_groups"
    countries = ("BE", "NL", "LU", "FR", "DE", "ES")
    default_country = "BE"
    site_url = "https://www.facebook.com/groups"
    actor = GROUPS_ACTOR

    def __init__(
        self,
        token: str = "",
        results_limit: int = 30,
        timeout_seconds: float = 240.0,
        urls: str = "",
        monthly_budget_usd: float = 4.0,
    ):
        super().__init__(token, results_limit, timeout_seconds, monthly_budget_usd)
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
