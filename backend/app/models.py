from __future__ import annotations

import re
from dataclasses import dataclass, field
from datetime import datetime, timezone
from typing import Any, Literal
from urllib.parse import urlsplit

from pydantic import AliasChoices, BaseModel, ConfigDict, Field, field_validator, model_validator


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
    updated_since: datetime | None = None
    sort: ListingSort = "recent"
    page: int = Field(default=1, ge=1)
    page_size: int = Field(default=25, ge=1, le=100)


def _normalize_alert_sources(value: list[str] | None) -> list[str]:
    from .sources.registry import resolve_source_name

    result: list[str] = []
    for item in value or []:
        cleaned = str(item or "").strip().lower()
        if not cleaned:
            continue
        normalized = resolve_source_name(cleaned)
        if normalized not in result:
            result.append(normalized)
    return result


def _normalize_alert_countries(value: list[str] | None) -> list[str]:
    result: list[str] = []
    for item in value or []:
        cleaned = str(item or "").strip().upper()
        if not cleaned:
            continue
        if len(cleaned) != 2 or not cleaned.isalpha():
            raise ValueError("countries must contain 2-letter ISO codes")
        if cleaned not in result:
            result.append(cleaned)
    return result


def _validate_alert_webhook(value: str) -> str:
    cleaned = (value or "").strip()
    if not cleaned:
        return ""
    if any(ord(char) < 32 or char.isspace() for char in cleaned):
        raise ValueError("webhook_url must not contain whitespace or control characters")
    try:
        parts = urlsplit(cleaned)
        _ = parts.port
    except ValueError as exc:
        raise ValueError("webhook_url is not a valid URL") from exc
    if parts.scheme.lower() != "https" or not parts.hostname:
        raise ValueError("webhook_url must use https:// and include a host")
    from .core.net_guard import is_public_host_literal

    if not is_public_host_literal(parts.hostname):
        raise ValueError("webhook_url must point to a public internet host")
    return cleaned


class AlertRuleFields(BaseModel):
    """Saved server-side search that triggers notifications on newly discovered listings."""

    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True)

    name: str = Field(min_length=1, max_length=120)
    query: str = Field(default="", max_length=300)
    sources: list[str] = Field(default_factory=list)
    countries: list[str] = Field(default_factory=list)
    brand: str = Field(default="", max_length=80)
    model: str = Field(default="", max_length=80)
    fuel: str = Field(default="", max_length=40)
    gearbox: str = Field(default="", max_length=40)
    body_type: str = Field(default="", max_length=60)
    min_price: float | None = Field(default=None, ge=0)
    max_price: float | None = Field(default=None, ge=0)
    min_year: int | None = Field(default=None, ge=1950, le=2039)
    max_year: int | None = Field(default=None, ge=1950, le=2039)
    min_mileage_km: int | None = Field(default=None, ge=0)
    max_mileage_km: int | None = Field(default=None, ge=0)
    webhook_url: str = Field(default="", max_length=500)
    fcm_token: str = Field(default="", max_length=4096)
    enabled: bool = True
    # Language of the phone, for the text of the notification.
    language: Literal["fr", "nl"] = "fr"
    # Firebase uid that owns the rule; required for server-side plan checks (empty = legacy rule).
    # Accepts both snake_case (API) and camelCase (Android) keys; sending both is rejected.
    user_id: str = Field(
        default="",
        max_length=128,
        validation_alias=AliasChoices("user_id", "userId"),
    )

    @field_validator("user_id")
    @classmethod
    def _user_id(cls, value: str) -> str:
        cleaned = (value or "").strip()
        if cleaned and not re.fullmatch(r"[A-Za-z0-9_.-]{1,128}", cleaned):
            raise ValueError("user_id contains invalid characters")
        return cleaned

    @field_validator("sources")
    @classmethod
    def _sources(cls, value: list[str]) -> list[str]:
        return _normalize_alert_sources(value)

    @field_validator("countries")
    @classmethod
    def _countries(cls, value: list[str]) -> list[str]:
        return _normalize_alert_countries(value)

    @field_validator("webhook_url")
    @classmethod
    def _webhook(cls, value: str) -> str:
        return _validate_alert_webhook(value)

    @model_validator(mode="after")
    def _validate_ranges(self) -> "AlertRuleFields":
        if self.min_price is not None and self.max_price is not None and self.min_price > self.max_price:
            raise ValueError("min_price must be less than or equal to max_price")
        if self.min_year is not None and self.max_year is not None and self.min_year > self.max_year:
            raise ValueError("min_year must be less than or equal to max_year")
        if (
            self.min_mileage_km is not None
            and self.max_mileage_km is not None
            and self.min_mileage_km > self.max_mileage_km
        ):
            raise ValueError("min_mileage_km must be less than or equal to max_mileage_km")
        return self


class AlertRuleCreate(AlertRuleFields):
    pass


class AlertRuleUpdate(BaseModel):
    """Partial update. Omitted fields keep their value; explicit null clears nullable filters."""

    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True)

    name: str | None = Field(default=None, min_length=1, max_length=120)
    query: str | None = Field(default=None, max_length=300)
    sources: list[str] | None = None
    countries: list[str] | None = None
    brand: str | None = Field(default=None, max_length=80)
    model: str | None = Field(default=None, max_length=80)
    fuel: str | None = Field(default=None, max_length=40)
    gearbox: str | None = Field(default=None, max_length=40)
    body_type: str | None = Field(default=None, max_length=60)
    min_price: float | None = Field(default=None, ge=0)
    max_price: float | None = Field(default=None, ge=0)
    min_year: int | None = Field(default=None, ge=1950, le=2039)
    max_year: int | None = Field(default=None, ge=1950, le=2039)
    min_mileage_km: int | None = Field(default=None, ge=0)
    max_mileage_km: int | None = Field(default=None, ge=0)
    webhook_url: str | None = Field(default=None, max_length=500)
    fcm_token: str | None = Field(default=None, max_length=4096)
    enabled: bool | None = None
    language: Literal["fr", "nl"] | None = None
    # Accepted so the API can explicitly refuse owner changes (403) instead of a generic 422.
    user_id: str | None = Field(
        default=None,
        max_length=128,
        validation_alias=AliasChoices("user_id", "userId"),
    )

    @field_validator("user_id")
    @classmethod
    def _user_id(cls, value: str | None) -> str | None:
        if value is None:
            return None
        cleaned = value.strip()
        if cleaned and not re.fullmatch(r"[A-Za-z0-9_.-]{1,128}", cleaned):
            raise ValueError("user_id contains invalid characters")
        return cleaned

    @field_validator("sources")
    @classmethod
    def _sources(cls, value: list[str] | None) -> list[str] | None:
        return None if value is None else _normalize_alert_sources(value)

    @field_validator("countries")
    @classmethod
    def _countries(cls, value: list[str] | None) -> list[str] | None:
        return None if value is None else _normalize_alert_countries(value)

    @field_validator("webhook_url")
    @classmethod
    def _webhook(cls, value: str | None) -> str | None:
        return None if value is None else _validate_alert_webhook(value)


class FollowedAdvert(BaseModel):
    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True)

    url: str = Field(min_length=1, max_length=500)
    title: str = Field(default="", max_length=300)
    price: float = Field(default=0, ge=0, le=10_000_000)


class FollowedList(BaseModel):
    """Every advert this phone follows. The list replaces the one sent before."""

    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True)

    fcm_token: str = Field(default="", max_length=4096)
    language: Literal["fr", "nl"] = "fr"
    adverts: list[FollowedAdvert] = Field(default_factory=list, max_length=30)


class AlertBrowser(BaseModel):
    """A browser of the web app that shows the alerts."""

    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True)

    token: str = Field(min_length=20, max_length=4096)
    language: Literal["fr", "nl"] = "fr"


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
    # Listings dropped by the quality agent (not vehicles for sale); never saved.
    listings_rejected: int = 0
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
