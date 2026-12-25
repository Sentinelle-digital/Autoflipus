from __future__ import annotations

from abc import ABC, abstractmethod

from ..models import ParseResult


class SourceAdapter(ABC):
    """A public search page source: URL builder + HTML parser (no network here)."""

    name: str
    countries: tuple[str, ...]
    default_country: str
    min_interval_seconds: float
    site_url: str
    category: str = "cars"
    # Public source state shown by /v1/sources. "robots_restricted" means the search pages
    # are disallowed by robots.txt, so the adapter stays idle even when a proxy is configured.
    availability: str = "active"
    access_note: str = ""
    # How the newest adverts can be followed minute by minute: "" (not possible),
    # "category" (one list for all cars) or "brand" (one list per brand).
    newest_scan: str = ""

    def supports(self, country: str) -> bool:
        return (country or "").strip().upper() in self.countries

    @abstractmethod
    def build_search_url(self, country: str, page: int = 1) -> str:
        raise NotImplementedError

    def build_newest_url(self, brand: str, page: int) -> str:
        """Category page used by the minute-by-minute watch; `brand` is empty for all cars."""
        raise NotImplementedError

    # True when the page of build_query_url already holds only what was typed.
    searches_text: bool = False

    def build_query_url(self, query: str) -> str:
        """Page of the site for a text typed in the web app; empty when the site has none we can read."""
        return ""

    @abstractmethod
    def parse_search_page(self, html: str, url: str, country: str) -> ParseResult:
        raise NotImplementedError
