from __future__ import annotations

from typing import Any
from urllib.parse import parse_qs, urlparse

from ..core.normalize import (
    absolute_url,
    canonical_fuel,
    canonical_gearbox,
    clean_text,
    derive_version,
    find_first_list,
    json_ld_nodes,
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


def _pick(mapping: dict[str, Any], *keys: str) -> Any:
    for key in keys:
        value = mapping.get(key)
        if value not in (None, "", [], {}):
            return value
    return None


def _dict_or_empty(value: Any) -> dict[str, Any]:
    return value if isinstance(value, dict) else {}


def _first_scalar(payload: Any, keys: set[str], max_depth: int = 8) -> Any:
    stack: list[tuple[Any, int]] = [(payload, 0)]
    while stack:
        item, depth = stack.pop(0)
        if depth > max_depth:
            continue
        if isinstance(item, dict):
            for key, value in item.items():
                if key in keys and isinstance(value, (int, float, str)):
                    return value
            for value in item.values():
                if isinstance(value, (dict, list)):
                    stack.append((value, depth + 1))
    return None


class MobileDeAdapter(SourceAdapter):
    name = "mobilede"
    countries = ("DE",)
    default_country = "DE"
    min_interval_seconds = 10.0
    site_url = "https://suchen.mobile.de"
    availability = "robots_restricted"
    access_note = (
        "Search pages (search.html) are disallowed by robots.txt. "
        "A proxy does not change robots.txt; an authorised API/partner access is required."
    )

    def build_search_url(self, country: str, page: int = 1) -> str:
        url = (
            "https://suchen.mobile.de/fahrzeuge/search.html"
            "?damageUnrepaired=NO_DAMAGE_UNREPAIRED&isSearchRequest=true"
            f"&pageNumber={page}&scopeId=C&sortOption=relevance_desc"
        )
        return url

    def parse_search_page(self, html: str, url: str, country: str) -> ParseResult:
        page = 1
        try:
            page = max(1, int(parse_qs(urlparse(url).query).get("pageNumber", ["1"])[0]))
        except (TypeError, ValueError):
            pass

        listings = self._parse_json_ld(html, country)
        total_pages: int | None = None
        if not listings:
            payload = next_data(html)
            if payload:
                page_props = ((payload.get("props") or {}).get("pageProps") or {})
                raw_items = find_first_list(page_props, ("listings", "results", "ads", "searchResults"))
                for raw in raw_items:
                    if isinstance(raw, dict):
                        listing = self._parse_generic(raw, country)
                        if listing is not None:
                            listings.append(listing)
                total_pages_raw = _first_scalar(payload, {"totalPages", "pageCount"})
                if isinstance(total_pages_raw, (int, float)):
                    total_pages = int(total_pages_raw)

        if total_pages is not None:
            has_next = page < total_pages
        else:
            has_next = len(listings) >= 20
        return ParseResult(listings=listings, has_next=has_next and bool(listings))

    def _parse_json_ld(self, html: str, country: str) -> list[Listing]:
        results: list[Listing] = []
        for node in json_ld_nodes(html):
            node_type = node.get("@type")
            if node_type not in ("ItemList", "SearchResultsPage"):
                continue
            elements = node.get("itemListElement") or []
            for element in elements:
                item = element.get("item") if isinstance(element, dict) else None
                if not isinstance(item, dict):
                    continue
                listing = self._parse_json_ld_item(item, country)
                if listing is not None:
                    results.append(listing)
        return results

    def _parse_json_ld_item(self, item: dict[str, Any], country: str) -> Listing | None:
        item_url = clean_text(item.get("url") or item.get("@id"))
        listing_url = absolute_url(self.site_url, item_url)
        listing_id = clean_text(item.get("sku") or item.get("vehicleIdentificationNumber"))
        if not listing_id and listing_url:
            from ..core.normalize import extract_trailing_id

            listing_id = extract_trailing_id(listing_url)
        if not listing_url or not listing_id:
            return None
        brand_raw = item.get("brand")
        brand = clean_text(brand_raw.get("name") if isinstance(brand_raw, dict) else brand_raw)
        model = clean_text(item.get("model"))
        title = clean_text(item.get("name")) or " ".join(p for p in (brand, model) if p)
        if not title:
            return None
        offers = _dict_or_empty(item.get("offers"))
        mileage = item.get("mileageFromOdometer")
        if isinstance(mileage, dict):
            mileage = mileage.get("value")
        seller = _dict_or_empty(offers.get("seller"))
        image = item.get("image")
        if isinstance(image, dict):
            image_candidates: list[Any] = [image.get("url")]
        elif isinstance(image, list):
            image_candidates = [entry.get("url") if isinstance(entry, dict) else entry for entry in image]
        else:
            image_candidates = [image]
        images = unique_strings(
            absolute_url(self.site_url, candidate)
            for candidate in image_candidates
            if isinstance(candidate, str) and candidate.strip()
        )
        image_url = images[0] if images else ""
        engine = _dict_or_empty(item.get("vehicleEngine"))
        power_hp = parse_power_hp(
            _pick(item, "powerHp", "power", "enginePower")
            or _pick(engine, "enginePower", "power")
        )
        version = derive_version(
            title,
            brand,
            model,
            explicit=clean_text(item.get("vehicleConfiguration") or item.get("trim") or item.get("version")),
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
            year=parse_year(item.get("vehicleModelDate") or item.get("year")),
            mileage_km=parse_mileage_km(mileage),
            price=parse_price(_pick(offers, "price", "lowPrice")),
            currency=clean_text(offers.get("priceCurrency")) or "EUR",
            fuel=canonical_fuel(item.get("fuelType")),
            power_hp=power_hp,
            gearbox=canonical_gearbox(item.get("vehicleTransmission")),
            body_type=clean_text(item.get("bodyType")),
            doors=parse_small_count(_pick(item, "numberOfDoors", "doors")),
            seats=parse_small_count(_pick(item, "numberOfSeats", "seats")),
            equipment=parse_equipment(_pick(item, "equipment", "features", "options")),
            seller_name=clean_text(seller.get("name")),
            seller_type=clean_text(seller.get("@type")),
            images=images,
            image_url=image_url,
            description=clean_text(item.get("description")),
            extra={"raw": item},
        )

    def _parse_generic(self, raw: dict[str, Any], country: str) -> Listing | None:
        href = _pick(raw, "url", "link", "detailUrl", "href")
        listing_url = absolute_url(self.site_url, href if isinstance(href, str) else "")
        listing_id_raw = _pick(raw, "id", "adId", "listingId", "uuid")
        listing_id = clean_text(listing_id_raw)
        if not listing_id and listing_url:
            from ..core.normalize import extract_trailing_id

            listing_id = extract_trailing_id(listing_url)
        if not listing_url or not listing_id:
            return None

        brand_raw = _pick(raw, "make", "brand", "manufacturer")
        brand_obj = _dict_or_empty(brand_raw)
        brand = clean_text(brand_obj.get("name") if brand_obj else brand_raw)
        model = clean_text(_pick(raw, "model", "modelName"))
        title = clean_text(_pick(raw, "title", "name")) or " ".join(p for p in (brand, model) if p)
        if not title:
            return None

        price_raw = _pick(raw, "price", "priceInfo", "pricing")
        currency = "EUR"
        if isinstance(price_raw, dict):
            currency = clean_text(price_raw.get("currency")) or "EUR"
            price = parse_price(_pick(price_raw, "amount", "value", "priceRaw", "gross", "price"))
        else:
            price = parse_price(price_raw)

        mileage_raw = _pick(raw, "mileage", "mileageInKm", "mileageKm", "kilometers")
        if isinstance(mileage_raw, dict):
            mileage_raw = _pick(mileage_raw, "value", "amount")
        year_raw = _pick(raw, "year", "firstRegistration", "constructionYear", "registrationDate")
        if isinstance(year_raw, dict):
            year_raw = _pick(year_raw, "date", "value", "year")

        location_raw = _pick(raw, "location", "city", "sellerLocation")
        if isinstance(location_raw, dict):
            location = clean_text(_pick(location_raw, "city", "name", "cityName"))
        else:
            location = clean_text(location_raw)

        seller_raw = _pick(raw, "seller", "dealer", "advertiser")
        if isinstance(seller_raw, dict):
            seller_name = clean_text(_pick(seller_raw, "name", "companyName", "displayName"))
            seller_type = clean_text(_pick(seller_raw, "type", "sellerType"))
        else:
            seller_name = clean_text(seller_raw)
            seller_type = ""

        image_raw = _pick(raw, "images", "image", "imageUrl", "mainImage", "thumbnail")
        image_entries = image_raw if isinstance(image_raw, list) else [image_raw]
        image_candidates: list[str] = []
        for entry in image_entries:
            if isinstance(entry, dict):
                entry = _pick(entry, "url", "src", "href", "largeUrl", "mediumUrl")
            if isinstance(entry, str) and entry.strip():
                image_candidates.append(absolute_url(self.site_url, entry))
        images = unique_strings(image_candidates)
        image_url = images[0] if images else ""
        version = derive_version(
            title,
            brand,
            model,
            explicit=clean_text(_pick(raw, "version", "trim", "modelVersionInput", "subtitle")),
        )

        return Listing(
            source=self.name,
            source_listing_id=listing_id,
            country=clean_text(_pick(raw, "country", "countryCode")).upper() or country,
            url=listing_url,
            title=title,
            brand=brand,
            model=model,
            version=version,
            year=parse_year(year_raw),
            mileage_km=parse_mileage_km(mileage_raw),
            price=price,
            currency=currency,
            fuel=canonical_fuel(_pick(raw, "fuel", "fuelType")),
            power_hp=parse_power_hp(_pick(raw, "powerHp", "power", "enginePower", "hp")),
            gearbox=canonical_gearbox(_pick(raw, "gearbox", "transmission", "gearType")),
            body_type=clean_text(_pick(raw, "bodyType", "body", "category")),
            doors=parse_small_count(_pick(raw, "doors", "numberOfDoors")),
            seats=parse_small_count(_pick(raw, "seats", "numberOfSeats")),
            equipment=parse_equipment(_pick(raw, "equipment", "features", "options")),
            location=location,
            seller_name=seller_name,
            seller_type=seller_type,
            images=images,
            image_url=image_url,
            description=clean_text(_pick(raw, "description", "subtitle", "summary")),
            extra={"raw": raw},
        )
