from __future__ import annotations

from dataclasses import dataclass, field
from datetime import datetime, timezone
from typing import Any, Literal

from pydantic import BaseModel, Field, field_validator


def utcnow() -> datetime:
    return datetime.now(timezone.utc)


def iso_now() -> str:
    return utcnow().isoformat(timespec="seconds")


class Listing(BaseModel):
    """Normalised car listing shared by every source adapter."""

    source: str
    source_listing_id: str
    country: str
    url: str
    title: str
    brand: str = ""
    model: str = ""
    version: str = ""
    year: int | None = None
    mileage_km: int | None = None
    price: float | None = None
    currency: str = "EUR"
    fuel: str = ""
    power_hp: int | None = None
    gearbox: str = ""
    body_type: str = ""
    doors: int | None = None
    seats: int | None = None
    equipment: list[str] = Field(default_factory=list)
    location: str = ""
    seller_type: str = ""
    seller_name: str = ""
    seller_phone: str = ""
    image_url: str = ""
    images: list[str] = Field(default_factory=list)
    description: str = ""
    published_label: str = ""
    extra: dict[str, Any] = Field(default_factory=dict)
    fingerprint: str = ""
    canonical_url: str = ""
    dedup_hash: str = ""
    first_seen_at: datetime = Field(default_factory=utcnow)
    last_seen_at: datetime = Field(default_factory=utcnow)
    is_active: bool = True

    @field_validator("source", "source_listing_id", "url", "title")
    @classmethod
    def _required_text(cls, value: str) -> str:
        cleaned = (value or "").strip()
        if not cleaned:
            raise ValueError("must not be empty")
        return cleaned

    @field_validator("country")
    @classmethod
    def _country_upper(cls, value: str) -> str:
        cleaned = (value or "").strip().upper()
        if len(cleaned) != 2:
            raise ValueError("country must be a 2-letter ISO code")
        return cleaned

    def model_post_init(self, __context: Any) -> None:
        from .core.normalize import canonical_url, dedup_hash

        if not self.fingerprint:
            self.fingerprint = make_fingerprint(self)
        if not self.canonical_url:
            self.canonical_url = canonical_url(self.url)
        if not self.dedup_hash:
            self.dedup_hash = dedup_hash(
                title=self.title,
                price=self.price,
                mileage_km=self.mileage_km,
                year=self.year,
            )
        if self.image_url and not self.images:
            self.images = [self.image_url]
        elif self.images and not self.image_url:
            self.image_url = self.images[0]


def make_fingerprint(listing: Listing) -> str:
    """Stable content key (price excluded) used to spot the same car across captures."""
    from .core.normalize import content_fingerprint

    return content_fingerprint(
        brand=listing.brand,
        model=listing.model,
        year=listing.year,
        mileage_km=listing.mileage_km,
        title=listing.title,
    )


ListingSort = Literal[
    "recent",
    "price_asc",
    "price_desc",
    "mileage_asc",
    "mileage_desc",
    "year_asc",
    "year_desc",
]


class ListingQuery(BaseModel):
    query: str = ""
    country: str | None = None
    sources: list[str] | None = None
    brand: str | None = None
    model: str | None = None
    fuel: str | None = None
    gearbox: str | None = None
    body_type: str | None = None
    min_price: float | None = None
    max_price: float | None = None
    min_year: int | None = None
    max_year: int | None = None
    min_mileage_km: int | None = None
    max_mileage_km: int | None = None
    sort: ListingSort = "recent"
    page: int = Field(default=1, ge=1)
    page_size: int = Field(default=25, ge=1, le=100)


class ScrapeRequest(BaseModel):
    sources: list[str] = Field(default_factory=list)
    countries: list[str] = Field(default_factory=list)
    query: str = ""
    max_pages: int = Field(default=1, ge=1, le=5)


class ScrapeRunSummary(BaseModel):
    run_id: int | None = None
    source: str
    country: str
    status: str
    pages_fetched: int = 0
    listings_seen: int = 0
    listings_created: int = 0
    listings_updated: int = 0
    listings_duplicates: int = 0
    price_changes: int = 0
    error: str | None = None
    started_at: datetime
    finished_at: datetime | None = None


@dataclass
class ParseResult:
    listings: list[Listing] = field(default_factory=list)
    has_next: bool = False


@dataclass
class SourceSoftState:
    consecutive_failures: int = 0
    paused_until: float = 0.0
    slow_until: float = 0.0
    interval_multiplier: float = 1.0
    last_error: str = ""
    last_success_at: float | None = None
    last_failure_at: float | None = None
