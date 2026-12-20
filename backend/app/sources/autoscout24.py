from __future__ import annotations

from urllib.parse import parse_qs, urlparse

from ..core.normalize import (
    absolute_url,
    canonical_fuel,
    canonical_gearbox,
    clean_text,
    derive_version,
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

_COUNTRY_CONFIG = {
    "BE": ("www.autoscout24.be", "fr", "B"),
    "FR": ("www.autoscout24.fr", "fr", "F"),
    "DE": ("www.autoscout24.de", "de", "D"),
    "NL": ("www.autoscout24.nl", "nl", "N"),
}


class AutoScout24Adapter(SourceAdapter):
    name = "autoscout24"
    countries = ("BE", "FR", "DE", "NL")
    default_country = "BE"
    min_interval_seconds = 12.0
    site_url = "https://www.autoscout24.be"
    availability = "robots_restricted"
    access_note = (
        "Search pages (/fr/lst, /nl/lst, ...) are disallowed by robots.txt. "
        "A proxy does not change robots.txt; an authorised API/partner access is required."
    )

    def build_search_url(self, country: str, page: int = 1) -> str:
        code = (country or self.default_country).upper()
        domain, lang, cy = _COUNTRY_CONFIG.get(code, _COUNTRY_CONFIG[self.default_country])
        url = (
            f"https://{domain}/{lang}/lst?atype=C&cy={cy}&desc=0&sort=standard"
            "&source=listpage&ustate=N%2CU"
        )
        if page > 1:
            url += f"&page={page}"
        return url

    def parse_search_page(self, html: str, url: str, country: str) -> ParseResult:
        code = (country or self.default_country).upper()
        domain, lang, _ = _COUNTRY_CONFIG.get(code, _COUNTRY_CONFIG[self.default_country])
        base = f"https://{domain}"
        payload = next_data(html)
        if not payload:
            return ParseResult()
        page_props = ((payload.get("props") or {}).get("pageProps") or {})
        raw_items = page_props.get("listings") or []
        if not isinstance(raw_items, list):
            return ParseResult()

        listings: list[Listing] = []
        for raw in raw_items:
            if not isinstance(raw, dict):
                continue
            listing = self._parse_listing(raw, base, code)
            if listing is not None:
                listings.append(listing)

        current_page = 1
        try:
            current_page = max(1, int(parse_qs(urlparse(url).query).get("page", ["1"])[0]))
        except (TypeError, ValueError):
            pass
        total_pages = 1
        try:
            total_pages = max(1, int(page_props.get("numberOfPages") or 1))
        except (TypeError, ValueError):
            pass
        return ParseResult(listings=listings, has_next=current_page < total_pages and bool(listings))

    def _parse_listing(self, raw: dict, base: str, country: str) -> Listing | None:
        href = raw.get("url")
        listing_url = absolute_url(base, href)
        listing_id = clean_text(raw.get("id")) or clean_text(raw.get("identifier", {}).get("legacyId") if isinstance(raw.get("identifier"), dict) else "")
        if not listing_url or not listing_id:
            return None

        vehicle = raw.get("vehicle") if isinstance(raw.get("vehicle"), dict) else {}
        price_info = raw.get("price") if isinstance(raw.get("price"), dict) else {}
        location = raw.get("location") if isinstance(raw.get("location"), dict) else {}
        seller = raw.get("seller") if isinstance(raw.get("seller"), dict) else {}
        tracking = raw.get("tracking") if isinstance(raw.get("tracking"), dict) else {}
        details = raw.get("vehicleDetails") if isinstance(raw.get("vehicleDetails"), list) else []

        def detail(icon: str) -> str:
            for entry in details:
                if isinstance(entry, dict) and entry.get("iconName") == icon:
                    return clean_text(entry.get("data"))
            return ""

        brand = clean_text(vehicle.get("make"))
        model = clean_text(vehicle.get("model"))
        raw_version = clean_text(vehicle.get("modelVersionInput")) or clean_text(raw.get("title"))
        title = raw_version if (not brand or brand.lower() in raw_version.lower()) else f"{brand} {raw_version}".strip()
        if not title:
            title = f"{brand} {model}".strip()
        if not title:
            return None
        version = derive_version(raw_version, brand, model)

        mileage = (
            parse_mileage_km(vehicle.get("mileageInKm"))
            or parse_mileage_km(tracking.get("mileage"))
            or parse_mileage_km(detail("mileage_odometer"))
        )
        year = (
            parse_year(tracking.get("firstRegistration"))
            or parse_year(detail("calendar"))
        )
        price = parse_price(price_info.get("priceRaw"))
        if price is None:
            price = parse_price(price_info.get("priceFormatted"))

        raw_images = raw.get("images") if isinstance(raw.get("images"), list) else []
        images = unique_strings(
            absolute_url(base, image) for image in raw_images if isinstance(image, str) and image.strip()
        )
        image_url = images[0] if images else ""
        subtitle = clean_text(vehicle.get("subtitle"))
        power_hp = parse_power_hp(detail("speedometer")) or parse_power_hp(
            vehicle.get("powerHp") or vehicle.get("power")
        )
        doors = parse_small_count(vehicle.get("numberOfDoors") or vehicle.get("doors"))
        seats = parse_small_count(vehicle.get("numberOfSeats") or vehicle.get("seats"))

        phone = ""
        phones = seller.get("phones") if isinstance(seller.get("phones"), list) else []
        for entry in phones:
            if isinstance(entry, dict):
                phone = clean_text(entry.get("callTo") or entry.get("formattedNumber"))
                if phone:
                    break

        location_text = " ".join(
            part for part in (clean_text(location.get("zip")), clean_text(location.get("city"))) if part
        )
        seller_name = clean_text(seller.get("companyName")) or clean_text(seller.get("contactName"))
        seller_type = clean_text(seller.get("type"))

        return Listing(
            source=self.name,
            source_listing_id=listing_id,
            country=clean_text(location.get("countryCode")).upper() or country,
            url=listing_url,
            title=title,
            brand=brand,
            model=model,
            version=version,
            year=year,
            mileage_km=mileage,
            price=price,
            currency="EUR",
            fuel=canonical_fuel(vehicle.get("fuel") or detail("gas_pump")),
            power_hp=power_hp,
            gearbox=canonical_gearbox(vehicle.get("transmission") or detail("gearbox")),
            doors=doors,
            seats=seats,
            equipment=parse_equipment(subtitle),
            location=location_text,
            seller_type=seller_type,
            seller_name=seller_name,
            seller_phone=phone,
            image_url=image_url,
            images=images,
            description=subtitle,
            extra={"raw": raw},
        )
