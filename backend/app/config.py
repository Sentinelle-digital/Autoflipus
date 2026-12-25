import re
from datetime import date
from functools import lru_cache
from typing import Any

from pydantic import AliasChoices, Field, SecretStr, field_validator
from pydantic_settings import BaseSettings, SettingsConfigDict

from .core.proxy import normalize_proxy_url

_LOG_LEVELS = {"DEBUG", "INFO", "WARNING", "ERROR", "CRITICAL"}


class Settings(BaseSettings):
    """Runtime configuration. All values can be overridden with AUTOFLIP_* env vars."""

    model_config = SettingsConfigDict(
        env_file=".env",
        env_prefix="AUTOFLIP_",
        populate_by_name=True,
        extra="ignore",
    )

    app_name: str = "AutoFlip Scraping Backend"
    version: str = "0.3.0"

    # Storage
    database_path: str = "data/autoflip_scraper.db"

    # API auth: production requires AUTOFLIP_API_KEY. Dev mode must be explicit.
    api_key: str = ""
    dev_mode: bool = Field(
        default=False,
        validation_alias=AliasChoices("AUTOFLIP_DEV_MODE", "DEV_MODE"),
    )
    environment: str = Field(
        default="production",
        validation_alias=AliasChoices("AUTOFLIP_ENVIRONMENT", "ENVIRONMENT"),
    )
    # Addresses of the web app, comma separated. Empty = no browser may call the API.
    cors_origins: str = ""
    # Secret for operator routes (/v1/scrape). Never shipped in the app; empty = route disabled.
    admin_token: SecretStr = SecretStr("")
    # Per-client limit on API calls (requests per minute, 0 = off).
    api_rate_limit_per_minute: int = Field(default=120, ge=0, le=100_000)
    # Searches one account may make in the web app (requests per minute, 0 = off).
    web_searches_per_minute: int = Field(default=12, ge=0, le=1000)
    # Behind Render/another proxy: take the client IP from the last X-Forwarded-For hop.
    trust_forwarded_for: bool = False
    # Header where the proxy writes the client IP by itself (Fly.io: Fly-Client-IP). Set it only behind a
    # proxy that overwrites the header, else a client could choose its own address.
    client_ip_header: str = ""

    # Logging
    log_level: str = "INFO"
    log_json: bool = False

    # HTTP / scraping behaviour
    user_agent: str = "AutoFlipBot/1.0 (public listings; +https://autoflip.example)"
    rotate_user_agents: bool = True
    robots_enforce: bool = True
    robots_cache_ttl_seconds: int = Field(default=3600, ge=0, le=86400)
    http_timeout_seconds: float = Field(default=20.0, gt=0, le=120)
    http_max_retries: int = Field(default=2, ge=0, le=5)
    retry_base_delay_seconds: float = Field(default=1.5, ge=0, le=60)
    # Optional compliant/authorised HTTP proxy for every adapter (for example a paid proxy plan).
    proxy_url: str = ""
    rate_limit_multiplier: float = Field(default=1.0, ge=0.05, le=100)
    jitter_seconds: float = Field(default=1.5, ge=0, le=60)
    max_pages_per_run: int = Field(default=3, ge=1, le=20)

    # Soft mode: slow down, then pause a source when it keeps failing or blocking us.
    soft_slow_after_failures: int = Field(default=2, ge=1, le=100)
    soft_pause_after_failures: int = Field(default=3, ge=1, le=100)
    soft_cooldown_seconds: int = Field(default=900, ge=1, le=86400)
    soft_slow_multiplier: float = Field(default=2.0, ge=1.0, le=100)
    soft_slow_duration_seconds: int = Field(default=1800, ge=1, le=86400)

    # Optional periodic ingestion inside the API process.
    scheduler_enabled: bool = False
    scheduler_interval_minutes: int = Field(default=15, ge=1, le=1440)
    # Per-source overrides: "2dehands:15,vroom:60" (minutes).
    scheduler_source_intervals: str = ""
    scheduler_sources: str = ""
    scheduler_countries: str = ""
    scheduler_query: str = ""
    scheduler_max_pages: int = Field(default=1, ge=1, le=5)

    # Sources that support it (2ememain, Marktplaats): follow only the newest adverts, and only
    # when an enabled alert is waiting for them. Meant for one-minute intervals.
    scheduler_newest_first: bool = True

    # Keep alert rules in Firestore: needed on hosts whose disk is wiped at every restart.
    alert_rules_firestore_enabled: bool = False
    alert_rules_collection: str = "server_alert_rules"

    # Adverts followed by Pro accounts: minutes between two looks at the price of the same page.
    followed_check_minutes: int = Field(default=180, ge=15, le=10_080)

    # Server-side alerts (webhook and/or FCM HTTP v1) and optional Firestore REST sync.
    alert_webhook_timeout_seconds: float = Field(default=5.0, gt=0, le=30)
    firebase_credentials_file: str = ""
    firebase_credentials_json: SecretStr = SecretStr("")
    firebase_project_id: str = ""
    firestore_sync_enabled: bool = False
    firestore_collection: str = "autoflip_listings"
    # Must match the database the Android app reads (R.string.firestore_database_id).
    firestore_database_id: str = "(default)"

    # Facebook Marketplace / public groups through Apify (token kept on the server only).
    apify_token: SecretStr = SecretStr("")
    apify_marketplace_urls: str = ""
    apify_group_urls: str = ""
    apify_results_limit: int = Field(default=15, ge=1, le=200)
    apify_timeout_seconds: float = Field(default=240.0, gt=0, le=600)
    # Runs stop once this month's Apify spend reaches this amount (free plan: 5 $).
    apify_monthly_budget_usd: float = Field(default=4.0, ge=0, le=10_000)
    apify_include_details: bool = True

    # Server-side plan enforcement: server alerts require Pro/Business (or an active trial).
    # Secure by default: alert routes need a Firebase token unless explicitly disabled.
    plan_enforcement_enabled: bool = True
    entitlement_cache_seconds: int = Field(default=60, ge=0, le=3600)
    # Free Pro days given once to each new account. 0 = no trial.
    trial_days: int = Field(default=14, ge=0, le=90)
    # No trial stops before this date (YYYY-MM-DD). Empty while Pro cannot be bought: no trial stops.
    # When sales open, pick a date a week ahead, so that everybody sees the end coming in the app.
    trials_run_until: date | None = None
    # Enabled alert rules one account may keep on the server, whatever its plan.
    alert_rules_per_user: int = Field(default=20, ge=1, le=1000)
    # When all accounts together reach this number, trial accounts cannot add rules. Paid ones can.
    alert_rules_trial_cap: int = Field(default=300, ge=0, le=100_000)

    # Stripe payments. Empty key = the app says that payment is not open yet.
    stripe_secret_key: SecretStr = SecretStr("")
    stripe_webhook_secret: SecretStr = SecretStr("")
    # Real money. These two wait here, unused, until sales open.
    stripe_live_secret_key: SecretStr = SecretStr("")
    stripe_live_webhook_secret: SecretStr = SecretStr("")
    # The switch that opens sales to everybody. Payments stay off while something required is missing.
    sales_open: bool = False
    # Seller shown in the sales terms, parts separated by ";": name; address; BCE number; e-mail.
    seller_details: SecretStr = SecretStr("")
    # E-mails required by law (acknowledgement of a withdrawal): smtps://user:password@host:465
    smtp_url: SecretStr = SecretStr("")
    mail_from: str = ""
    # Firebase uids allowed to pay in test mode (comma separated).
    stripe_test_uids: SecretStr = SecretStr("")
    # AI credit packs: off while the app opens without AI. Packs already paid are still credited.
    stripe_credits_enabled: bool = False
    # Public address of this server, for the pages shown after a payment.
    public_base_url: str = ""

    # Off: Google is never called and /v1/ai answers 503, whoever has the key of the app.
    ai_enabled: bool = False
    # AI analyses made by the server, on the Gemini credit of the Firebase project. The service
    # account is used when there is no key.
    gemini_api_key: SecretStr = SecretStr("")
    # Per account and per day. Free: same number as PlanCatalog.FREE in the app.
    ai_free_daily_limit: int = Field(default=2, ge=0, le=1000)
    # Pro is unlimited for a person; this stops a script.
    ai_pro_daily_limit: int = Field(default=100, ge=1, le=10_000)
    # Automatic check of the results after a search (about 0.2 cent each).
    ai_free_daily_audits: int = Field(default=20, ge=0, le=1000)
    ai_pro_daily_audits: int = Field(default=200, ge=0, le=10_000)
    # What all the free analyses together may cost per day: many fake accounts cannot empty the credit.
    ai_free_daily_budget_usd: float = Field(default=1.0, ge=0, le=1000)
    ai_requests_per_minute: int = Field(default=10, ge=0, le=1000)

    @field_validator("trials_run_until", mode="before")
    @classmethod
    def _empty_date(cls, value: Any) -> Any:
        return None if isinstance(value, str) and not value.strip() else value

    @field_validator("api_key")
    @classmethod
    def _strip_api_key(cls, value: str) -> str:
        return (value or "").strip()

    @field_validator(
        "stripe_secret_key",
        "stripe_webhook_secret",
        "stripe_test_uids",
        "stripe_live_secret_key",
        "stripe_live_webhook_secret",
        "seller_details",
        "smtp_url",
        "gemini_api_key",
    )
    @classmethod
    def _strip_secret(cls, value: SecretStr) -> SecretStr:
        return SecretStr(value.get_secret_value().strip())

    @field_validator("public_base_url")
    @classmethod
    def _validate_public_base_url(cls, value: str) -> str:
        cleaned = (value or "").strip().rstrip("/")
        if cleaned and not cleaned.startswith("https://"):
            raise ValueError("must start with https://")
        return cleaned

    @field_validator("database_path", "user_agent")
    @classmethod
    def _non_empty(cls, value: str) -> str:
        cleaned = (value or "").strip()
        if not cleaned:
            raise ValueError("must not be empty")
        return cleaned

    @field_validator("proxy_url")
    @classmethod
    def _validate_proxy(cls, value: str) -> str:
        return normalize_proxy_url(value)

    @field_validator("log_level")
    @classmethod
    def _validate_log_level(cls, value: str) -> str:
        level = (value or "INFO").strip().upper()
        if level not in _LOG_LEVELS:
            raise ValueError(f"must be one of: {', '.join(sorted(_LOG_LEVELS))}")
        return level

    @field_validator("scheduler_source_intervals")
    @classmethod
    def _validate_scheduler_source_intervals(cls, value: str) -> str:
        from .services.scheduler import parse_source_intervals

        cleaned = (value or "").strip()
        parse_source_intervals(cleaned)
        return cleaned

    @field_validator("firebase_credentials_file", "firebase_project_id")
    @classmethod
    def _strip_firebase_text(cls, value: str) -> str:
        return (value or "").strip()

    @field_validator("firebase_credentials_json", mode="before")
    @classmethod
    def _strip_firebase_json(cls, value):
        if isinstance(value, SecretStr):
            return SecretStr(value.get_secret_value().strip())
        return SecretStr(str(value or "").strip())

    @field_validator("firestore_collection", "alert_rules_collection")
    @classmethod
    def _validate_firestore_collection(cls, value: str) -> str:
        cleaned = (value or "").strip()
        if not re.fullmatch(r"[A-Za-z0-9_-]{1,100}", cleaned):
            raise ValueError("must match [A-Za-z0-9_-]{1,100}")
        return cleaned

    @property
    def is_dev_mode(self) -> bool:
        """True only when development mode is explicitly requested."""
        return bool(self.dev_mode) or self.environment.strip().lower() in {"development", "dev"}

    @property
    def proxy_configured(self) -> bool:
        return bool(self.proxy_url)

    @property
    def firebase_credentials_json_value(self) -> str:
        return self.firebase_credentials_json.get_secret_value()


@lru_cache
def get_settings() -> Settings:
    return Settings()
