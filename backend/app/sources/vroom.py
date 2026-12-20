from __future__ import annotations

import re

from bs4 import BeautifulSoup

from ..core.normalize import (
    absolute_url,
    canonical_fuel,
    canonical_gearbox,
    clean_text,
    derive_version,
    extract_trailing_id,
    parse_mileage_km,
    parse_price,
    parse_year,
    unique_strings,
)
from ..models import Listing, ParseResult
from .base import SourceAdapter

_PRICE_RE = re.compile(r"(\d[\d\s.,]*?)\s*€")
_YEAR_RE = re.compile(r"\b(19[5-9]\d|20[0-3]\d)\b")
_KM_RE = re.compile(r"\bkm\b", re.I)


class VroomAdapter(SourceAdapter):
    name = "vroom"
    countries = ("BE",)
    default_country = "BE"
    min_interval_seconds = 8.0
    site_url = "https://www.vroom.be"

    def build_search_url(self, country: str, page: int = 1) -> str:
        base = "https://www.vroom.be/fr/offres/voitures-occasion"
        return base if page <= 1 else f"{base}?page={page}"

    def parse_search_page(self, html: str, url: str, country: str) -> ParseResult:
        soup = BeautifulSoup(html, "html.parser")
        listings: list[Listing] = []
        cards = 0
        for article in soup.select("article"):
            link = article.select_one("h3 a[href]")
            if link is None:
                continue
            href = clean_text(link.get("href"))
            if "/voitures-occasion/" not in href:
                continue
            cards += 1
            listing = self._parse_card(article, link, href, country)
            if listing is not None:
                listings.append(listing)
        return ParseResult(listings=listings, has_next=cards >= 20 and bool(listings))

    def _parse_card(self, article, link, href: str, country: str) -> Listing | None:
        listing_id = extract_trailing_id(href)
        listing_url = absolute_url(self.site_url, href)
        title = clean_text(link.get_text(" ", strip=True))
        if not listing_id or not listing_url or not title:
            return None

        paragraphs = [clean_text(p.get_text(" ", strip=True)) for p in article.find_all("p")]
        subtitle_el = link.find_next("p")
        subtitle = clean_text(subtitle_el.get_text(" ", strip=True)) if subtitle_el is not None else ""
        card_text = clean_text(article.get_text(" ", strip=True))

        price_match = _PRICE_RE.search(card_text)
        price = parse_price(price_match.group(1)) if price_match else None

        spec_text = next((p for p in paragraphs if _KM_RE.search(p) or _YEAR_RE.search(p)), "")
        year = parse_year(spec_text)
        mileage = parse_mileage_km(spec_text)
        fuel = ""
        gearbox = ""
        for paragraph in article.find_all("p"):
            if not spec_text:
                continue
            spans = [clean_text(span.get_text(" ", strip=True)) for span in paragraph.find_all("span")]
            for value in spans:
                if not value:
                    continue
                if not fuel and canonical_fuel(value) in {"Essence", "Diesel", "Hybride", "Électrique", "GPL"}:
                    fuel = canonical_fuel(value)
                elif not gearbox and canonical_gearbox(value) in {"Manuelle", "Automatique"}:
                    gearbox = canonical_gearbox(value)
            if fuel or gearbox:
                break
        if not fuel and spec_text:
            # Fallback on the full spec text (e.g. "Essence Manuelle").
            low = spec_text.lower()
            if "essence" in low or "benzine" in low:
                fuel = "Essence"
            elif "diesel" in low:
                fuel = "Diesel"
            elif "hybride" in low or "hybrid" in low:
                fuel = "Hybride"
            if "manuelle" in low or "manual" in low:
                gearbox = "Manuelle"
            elif "automatique" in low or "automatic" in low:
                gearbox = "Automatique"

        seller_line = ""
        for paragraph in reversed(paragraphs):
            if not paragraph or "€" in paragraph:
                continue
            if paragraph == subtitle or paragraph == spec_text:
                continue
            seller_line = paragraph
            break

        images = unique_strings(
            absolute_url(self.site_url, image.get("src") or image.get("data-src") or "")
            for image in article.find_all("img")
            if (image.get("src") or image.get("data-src"))
        )
        image_url = images[0] if images else ""

        words = title.split()
        brand = words[0] if words else ""
        model = " ".join(words[1:]) if len(words) > 1 else ""
        version = derive_version(title, brand, model, explicit=subtitle)
        return Listing(
            source=self.name,
            source_listing_id=listing_id,
            country=country,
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
            gearbox=gearbox,
            seller_name=seller_line,
            images=images,
            image_url=image_url,
            description=subtitle,
            extra={"subtitle": subtitle, "sellerLine": seller_line},
        )
