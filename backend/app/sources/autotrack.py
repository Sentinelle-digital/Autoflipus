from __future__ import annotations

import re
from typing import Any

from ..core.normalize import (
    absolute_url,
    canonical_fuel,
    canonical_gearbox,
    clean_text,
    derive_version,
    extract_trailing_id,
    json_ld_nodes,
    parse_mileage_km,
    parse_power_hp,
    parse_price,
    parse_small_count,
    parse_year,
    unique_strings,
)
from ..models import Listing, ParseResult
from .base import SourceAdapter

_KNOWN_FUELS = {"Essence", "Diesel", "Hybride", "Électrique", "GPL"}
_KNOWN_GEARBOXES = {"Manuelle", "Automatique"}
_POWER_RE = re.compile(r"\b(?:kw|pk|ch|cv|hp|ps)\b", re.I)
_TITLE_SUFFIX_RE = re.compile(r"\s*\|\s*AutoTrack\s*$", re.I)


def _dict_or_empty(value: Any) -> dict[str, Any]:
    return value if isinstance(value, dict) else {}


class AutoTrackAdapter(SourceAdapter):
    """AutoTrack.nl exposes its first page as JSON-LD ItemList; robots.txt forbids deeper pages."""

    name = "autotrack"
    countries = ("NL",)
    default_country = "NL"
    min_interval_seconds = 9.0
    site_url = "https://www.autotrack.nl"
    access_note = "Only the first /aanbod page is fetched: robots.txt disallows /aanbod/* and query strings."

    def build_search_url(self, country: str, page: int = 1) -> str:
        return f"{self.site_url}/aanbod"

    def parse_search_page(self, html: str, url: str, country: str) -> ParseResult:
        listings: list[Listing] = []
        for node in json_ld_nodes(html):
            if node.get("@type") != "ItemList":
                continue
            elements = node.get("itemListElement") or []
            if not isinstance(elements, list):
                continue
            for element in elements:
                item = element.get("item") if isinstance(element, dict) else None
                if not isinstance(item, dict):
                    continue
                listing = self._parse_item(item)
                if listing is not None:
                    listings.append(listing)
            if listings:
                break
        # Deeper pages and query strings are disallowed by robots.txt.
        return ParseResult(listings=listings, has_next=False)

    def _parse_item(self, item: dict[str, Any]) -> Listing | None:
        listing_url = absolute_url(self.site_url, clean_text(item.get("url")))
        listing_id = clean_text(item.get("sku")) or extract_trailing_id(listing_url)
        if not listing_url or not listing_id:
            return None

        title = _TITLE_SUFFIX_RE.sub("", clean_text(item.get("name"))).strip()
        brand = clean_text(item.get("brand"))
        model = clean_text(item.get("model"))
        if not title:
            title = " ".join(part for part in (brand, model) if part)
        if not title:
            return None

        configuration = clean_text(item.get("vehicleConfiguration"))
        parts = [clean_text(part) for part in configuration.split(",") if clean_text(part)]
        fuel = canonical_fuel(item.get("fuelType") or (parts[0] if parts else ""))
        gearbox = ""
        body_type = ""
        for part in parts:
            canonical_gear = canonical_gearbox(part)
            if not gearbox and canonical_gear in _KNOWN_GEARBOXES:
                gearbox = canonical_gear
                continue
            if (
                not body_type
                and part != (parts[0] if parts else "")
                and not _POWER_RE.search(part)
                and canonical_fuel(part) not in _KNOWN_FUELS
            ):
                body_type = part
        if not gearbox:
            canonical_gear = canonical_gearbox(item.get("vehicleTransmission"))
            if canonical_gear in _KNOWN_GEARBOXES:
                gearbox = canonical_gear
        body_type = clean_text(item.get("bodyType")) or body_type
        power_hp = parse_power_hp(configuration) or parse_power_hp(
            item.get("powerHp") or item.get("enginePower")
        )

        mileage_raw = item.get("mileageFromOdometer")
        if isinstance(mileage_raw, dict):
            mileage_raw = mileage_raw.get("value")
        mileage = parse_mileage_km(mileage_raw)

        offers = _dict_or_empty(item.get("offers"))
        if not offers and isinstance(item.get("offers"), list):
            offers = next((_dict_or_empty(entry) for entry in item["offers"] if isinstance(entry, dict)), {})
        seller = _dict_or_empty(offers.get("seller"))
        address = _dict_or_empty(seller.get("address"))
        location = clean_text(address.get("addressLocality"))

        image_raw = item.get("image")
        if isinstance(image_raw, list):
            image_entries: list[Any] = image_raw
        else:
            image_entries = [image_raw]
        image_candidates: list[str] = []
        for entry in image_entries:
            if isinstance(entry, dict):
                entry = entry.get("url") or entry.get("src")
            if isinstance(entry, str) and entry.strip():
                image_candidates.append(absolute_url(self.site_url, entry))
        images = unique_strings(image_candidates)

        return Listing(
            source=self.name,
            source_listing_id=listing_id,
            country="NL",
            url=listing_url,
            title=title,
            brand=brand,
            model=model,
            version=derive_version(title, brand, model),
            year=parse_year(item.get("vehicleModelDate") or item.get("productionDate")),
            mileage_km=mileage,
            price=parse_price(offers.get("price") or offers.get("lowPrice")),
            currency=clean_text(offers.get("priceCurrency")) or "EUR",
            fuel=fuel,
            power_hp=power_hp,
            gearbox=gearbox,
            body_type=body_type,
            doors=parse_small_count(item.get("numberOfDoors") or item.get("doors")),
            seats=parse_small_count(item.get("numberOfSeats") or item.get("seats")),
            location=location,
            seller_type=clean_text(seller.get("@type")),
            seller_name=clean_text(seller.get("name")),
            images=images,
            image_url=images[0] if images else "",
            description=configuration or clean_text(item.get("description")),
            extra={"raw": item},
        )
