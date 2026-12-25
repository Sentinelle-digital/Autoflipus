from __future__ import annotations

from typing import Any
from urllib.parse import quote_plus

from ..core.normalize import (
    absolute_url,
    canonical_fuel,
    canonical_gearbox,
    clean_text,
    derive_version,
    is_search_page_url,
    next_data,
    parse_equipment,
    parse_mileage_km,
    parse_power_hp,
    parse_price,
    parse_small_count,
    parse_year,
    unique_strings,
)
from ..models import Listing, ParseResult
from .base import SourceAdapter


class ClassifiedsAdapter(SourceAdapter):
    """Adapter for the eBay Classifieds Next.js group: 2dehands, 2ememain and Marktplaats."""

    searches_text = True

    def __init__(
        self,
        *,
        name: str,
        site_url: str,
        search_path: str,
        country: str,
        min_interval_seconds: float = 7.0,
        newest_scan: str = "",
    ):
        self.name = name
        self.site_url = site_url.rstrip("/")
        self.search_path = search_path if search_path.endswith("/") else search_path + "/"
        self.countries = (country,)
        self.default_country = country
        self.min_interval_seconds = min_interval_seconds
        self.newest_scan = newest_scan

    def build_search_url(self, country: str, page: int = 1) -> str:
        if page <= 1:
            return f"{self.site_url}{self.search_path}"
        return f"{self.site_url}{self.search_path}p/{page}/"

    def build_newest_url(self, brand: str, page: int) -> str:
        base = f"{self.site_url}{self.search_path}" + (f"{brand}/" if brand else "")
        return base if page <= 1 else f"{base}p/{page}/"

    def build_query_url(self, query: str) -> str:
        return f"{self.site_url}{self.search_path}q/{quote_plus(query)}/"

    def parse_search_page(self, html: str, url: str, country: str) -> ParseResult:
        payload = next_data(html)
        if not payload:
            return ParseResult()
        page_props = ((payload.get("props") or {}).get("pageProps") or {})
        search = page_props.get("searchRequestAndResponse") or {}
        raw_items = search.get("listings") or []
        if not isinstance(raw_items, list):
            return ParseResult()

        listings: list[Listing] = []
        for raw in raw_items:
            if not isinstance(raw, dict):
                continue
            listing = self._parse_listing(raw, country)
            if listing is not None:
                listings.append(listing)

        has_next = False
        total = search.get("totalResultCount")
        original = ((search.get("searchRequest") or {}).get("originalRequest") or {})
        pagination = original.get("pagination") or {}
        offset = pagination.get("offset")
        limit = pagination.get("limit")
        if isinstance(total, int) and isinstance(offset, int) and isinstance(limit, int):
            has_next = offset + limit < total
        elif isinstance(total, int) and listings:
            has_next = len(raw_items) < total
        else:
            has_next = len(raw_items) >= 30
        return ParseResult(listings=listings, has_next=has_next and bool(listings))

    def _parse_listing(self, raw: dict[str, Any], country: str) -> Listing | None:
        listing_id = clean_text(raw.get("itemId"))
        title = clean_text(raw.get("title")) or clean_text(raw.get("displayTitle"))
        if not listing_id or not title:
            return None

        # Never expose the search/index page as a listing URL: without a real detail URL the
        # listing cannot be linked or deduplicated safely, so skip it.
        vip_url = clean_text(raw.get("vipUrl"))
        if not vip_url:
            return None
        listing_url = absolute_url(self.site_url, vip_url)
        if not listing_url or is_search_page_url(listing_url):
            return None

        attrs: dict[str, Any] = {}
        for attr in raw.get("attributes") or []:
            if isinstance(attr, dict) and attr.get("key"):
                attrs.setdefault(str(attr["key"]), attr.get("value"))

        price_info = raw.get("priceInfo") if isinstance(raw.get("priceInfo"), dict) else {}
        cents = price_info.get("priceCents")
        price_type = clean_text(price_info.get("priceType")).upper()
        price: float | None = None
        if isinstance(cents, (int, float)) and cents > 0 and price_type not in {
            "SEE_OTHER",
            "NO_PRICE",
            "NOT_APPLICABLE",
            "FREE",
        }:
            price = round(float(cents) / 100.0, 2)

        location = raw.get("location") if isinstance(raw.get("location"), dict) else {}
        seller = raw.get("sellerInformation") if isinstance(raw.get("sellerInformation"), dict) else {}
        pictures = raw.get("pictures") if isinstance(raw.get("pictures"), list) else []
        image_candidates: list[Any] = []
        for picture in pictures:
            if isinstance(picture, dict):
                image_candidates.append(
                    picture.get("largeUrl") or picture.get("mediumUrl") or picture.get("url")
                )
        image_urls = raw.get("imageUrls") if isinstance(raw.get("imageUrls"), list) else []
        image_candidates.extend(image_urls)
        images = unique_strings(
            absolute_url(self.site_url, clean_text(candidate))
            for candidate in image_candidates
            if clean_text(candidate)
        )
        image_url = images[0] if images else ""

        model = clean_text(attrs.get("model"))
        brand = self._guess_brand(title, model)
        fuel_raw = attrs.get("fuel")
        gearbox_raw = attrs.get("transmission")
        version = derive_version(title, brand, model, explicit=clean_text(attrs.get("version")))
        power_hp = parse_power_hp(
            attrs.get("power") or attrs.get("enginePower") or attrs.get("powerHp") or attrs.get("hp")
        )
        doors = parse_small_count(attrs.get("doors") or attrs.get("numberOfDoors"))
        seats = parse_small_count(attrs.get("seats") or attrs.get("numberOfSeats"))
        equipment = parse_equipment(
            attrs.get("options") or attrs.get("equipment") or attrs.get("features")
        )

        return Listing(
            source=self.name,
            source_listing_id=listing_id,
            country=country,
            url=listing_url,
            title=title,
            brand=brand,
            model=model,
            version=version,
            year=parse_year(attrs.get("constructionYear")),
            mileage_km=parse_mileage_km(attrs.get("mileage")),
            price=price,
            currency="EUR",
            fuel=canonical_fuel(fuel_raw),
            power_hp=power_hp,
            gearbox=canonical_gearbox(gearbox_raw),
            body_type=clean_text(attrs.get("body")),
            doors=doors,
            seats=seats,
            equipment=equipment,
            location=clean_text(location.get("cityName")),
            seller_name=clean_text(seller.get("sellerName")),
            images=images,
            image_url=image_url,
            description=clean_text(raw.get("description") or raw.get("categorySpecificDescription")),
            published_label=clean_text(raw.get("date")),
            extra={"raw": raw},
        )

    @staticmethod
    def _guess_brand(title: str, model: str) -> str:
        if not model:
            return ""
        words = title.split()
        if len(words) < 2:
            return ""
        first = words[0]
        return first if len(first) >= 2 and first.isalpha() else ""
