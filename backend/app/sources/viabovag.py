from __future__ import annotations

import re
from typing import Any

from bs4 import BeautifulSoup

from ..core.normalize import (
    absolute_url,
    canonical_fuel,
    canonical_gearbox,
    clean_text,
    parse_mileage_km,
    parse_power_hp,
    parse_price,
    parse_year,
    unique_strings,
)
from ..core.vehicle_brands import brands_in, model_in
from ..models import Listing, ParseResult
from .base import SourceAdapter

_KNOWN_FUELS = {"Essence", "Diesel", "Hybride", "Électrique", "GPL"}
_KNOWN_GEARBOXES = {"Manuelle", "Automatique"}
_MULTI_WORD_BRANDS = ("alfa romeo", "aston martin", "land rover", "mercedes-benz", "mercedes benz", "rolls-royce")
_PRICE_RE = re.compile(r"\d{1,3}(?:\.\d{3})*(?:,\d+)?\s*,-")
_PAGE_RE = re.compile(r"/pagina-(\d+)(?:[/?#]|$)")


def _split_brand_model(heading: str) -> tuple[str, str]:
    cleaned = clean_text(heading)
    if not cleaned:
        return "", ""
    words = cleaned.split()
    lowered = [word.lower() for word in words]
    for brand in _MULTI_WORD_BRANDS:
        parts = brand.split()
        if lowered[: len(parts)] == parts:
            return " ".join(words[: len(parts)]), " ".join(words[len(parts) :])
    return words[0], " ".join(words[1:])


class ViaBovagAdapter(SourceAdapter):
    name = "viabovag"
    countries = ("NL",)
    default_country = "NL"
    min_interval_seconds = 9.0
    site_url = "https://www.viabovag.nl"

    def build_search_url(self, country: str, page: int = 1) -> str:
        base = f"{self.site_url}/auto/occasion"
        return base if page <= 1 else f"{base}/pagina-{page}"

    def build_query_url(self, query: str) -> str:
        brands = brands_in(query)
        if not brands:
            return ""
        brand = f"{self.site_url}/auto/merk-{brands[0]}"
        model = model_in(query).partition(" ")[0]
        # "golf gti" has a page for "golf", but "classe a" has none for "classe".
        return f"{brand}/model-{model}" if model and model_in(model) == model else brand

    def parse_search_page(self, html: str, url: str, country: str) -> ParseResult:
        soup = BeautifulSoup(html, "html.parser")
        listings: list[Listing] = []
        cards = soup.select('[data-testid="vehicle-card"]')
        for card in cards:
            listing = self._parse_card(card)
            if listing is not None:
                listings.append(listing)

        current_page = 1
        page_match = _PAGE_RE.search(url)
        if page_match:
            current_page = int(page_match.group(1))
        page_numbers: list[int] = []
        for link in soup.select("a[href]"):
            href = clean_text(link.get("href"))
            match = _PAGE_RE.search(href)
            if match:
                page_numbers.append(int(match.group(1)))
        has_next = any(number > current_page for number in page_numbers)
        return ParseResult(listings=listings, has_next=has_next and bool(listings))

    def _parse_card(self, card: Any) -> Listing | None:
        link = card.select_one("a[href]")
        if link is None:
            return None
        href = clean_text(link.get("href"))
        if not href or "/aanbod/" not in href:
            return None
        listing_url = absolute_url(self.site_url, href)
        slug = href.split("?", 1)[0].rstrip("/").rsplit("/", 1)[-1]
        listing_id = slug.rsplit("-", 1)[-1] if "-" in slug else slug
        if not listing_url or not listing_id:
            return None

        heading_el = card.select_one("h2")
        heading = clean_text(heading_el.get_text(" ", strip=True)) if heading_el is not None else ""
        version = ""
        if heading_el is not None:
            version_el = heading_el.find_next_sibling("span")
            if version_el is not None:
                version = clean_text(version_el.get_text(" ", strip=True))
        title = " ".join(part for part in (heading, version) if part)
        if not title:
            return None
        brand, model = _split_brand_model(heading or title)

        specs = [clean_text(item.get_text(" ", strip=True)) for item in card.select("li")]
        specs = [spec for spec in specs if spec]
        mileage: int | None = None
        year: int | None = None
        fuel = ""
        gearbox = ""
        power_hp: int | None = None
        equipment: list[str] = []
        for spec in specs:
            if mileage is None and re.search(r"\bkm\b", spec, re.I):
                mileage = parse_mileage_km(spec)
                if mileage is not None:
                    continue
            if year is None and re.search(r"\b(?:19|20)\d{2}\b|\b\d{1,2}[-/](?:19|20)\d{2}\b", spec):
                parsed_year = parse_year(spec)
                if parsed_year is not None:
                    year = parsed_year
                    continue
            if not fuel and canonical_fuel(spec) in _KNOWN_FUELS:
                fuel = canonical_fuel(spec)
                continue
            if not gearbox and canonical_gearbox(spec) in _KNOWN_GEARBOXES:
                gearbox = canonical_gearbox(spec)
                continue
            if power_hp is None and re.search(r"\b(?:pk|ch|cv|hp|ps)\b", spec, re.I):
                parsed_power = parse_power_hp(spec)
                if parsed_power is not None:
                    power_hp = parsed_power
                    continue
            equipment.append(spec)

        price: float | None = None
        price_label = ""
        for span in card.select("span"):
            text = clean_text(span.get_text(" ", strip=True))
            if text and len(text) <= 30 and _PRICE_RE.search(text):
                price_label = text
                price = parse_price(text.replace(",-", ""))
                break

        spec_set = set(specs)
        location = ""
        for span in card.select("span"):
            classes = span.get("class") or []
            if not (
                any("whitespace-nowrap" in css for css in classes)
                and any("text-ellipsis" in css for css in classes)
            ):
                continue
            text = clean_text(span.get_text(" ", strip=True))
            if (
                not text
                or text == version
                or text in spec_set
                or text in {"Bekijk details", "Bel aanbieder", "Vergelijk"}
                or _PRICE_RE.search(text)
            ):
                continue
            location = text
            break

        images = unique_strings(
            absolute_url(self.site_url, image.get("src"))
            for image in card.select("img[src]")
            if clean_text(image.get("src"))
        )
        return Listing(
            source=self.name,
            source_listing_id=listing_id,
            country="NL",
            url=listing_url,
            title=title,
            brand=brand,
            model=model,
            version=version,
            year=year,
            mileage_km=mileage,
            price=price,
            currency="EUR",
            fuel=fuel,
            power_hp=power_hp,
            gearbox=gearbox,
            equipment=equipment,
            location=location,
            seller_type="Dealer",
            images=images,
            image_url=images[0] if images else "",
            description=version,
            extra={
                "raw": {
                    "href": href,
                    "specs": specs,
                    "priceLabel": price_label,
                }
            },
        )
