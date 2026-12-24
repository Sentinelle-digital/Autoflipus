from __future__ import annotations

from .autoscout24 import AutoScout24Adapter
from .autotrack import AutoTrackAdapter
from .base import SourceAdapter
from .classifieds import ClassifiedsAdapter
from .facebook_apify import FacebookGroupsApifyAdapter, FacebookMarketplaceApifyAdapter
from .mobilede import MobileDeAdapter
from .viabovag import ViaBovagAdapter
from .vroom import VroomAdapter

ALIASES = {
    "autoscout24.be": "autoscout24",
    "autoscout24.fr": "autoscout24",
    "autoscout24.de": "autoscout24",
    "autoscout24.nl": "autoscout24",
    "as24": "autoscout24",
    "2dehands.be": "2dehands",
    "2ememain.be": "2ememain",
    "marktplaats.nl": "marktplaats",
    "mobile.de": "mobilede",
    "mobile": "mobilede",
    "vroom.be": "vroom",
    "viabovag.nl": "viabovag",
    "via-bovag": "viabovag",
    "via bovag": "viabovag",
    "autotrack.nl": "autotrack",
    "facebook": "facebook_marketplace",
    "marketplace": "facebook_marketplace",
    "fb_groups": "facebook_groups",
}


def build_adapters(settings=None) -> dict[str, SourceAdapter]:
    token = settings.apify_token.get_secret_value() if settings is not None else ""
    limit = settings.apify_results_limit if settings is not None else 30
    timeout = settings.apify_timeout_seconds if settings is not None else 240.0
    budget = settings.apify_monthly_budget_usd if settings is not None else 4.0
    details = settings.apify_include_details if settings is not None else True
    adapters: list[SourceAdapter] = [
        AutoScout24Adapter(),
        ClassifiedsAdapter(
            name="2dehands",
            site_url="https://www.2dehands.be",
            search_path="/l/auto-s/",
            country="BE",
        ),
        ClassifiedsAdapter(
            name="2ememain",
            site_url="https://www.2ememain.be",
            search_path="/l/autos/",
            country="BE",
            newest_scan="category",
        ),
        ClassifiedsAdapter(
            name="marktplaats",
            site_url="https://www.marktplaats.nl",
            search_path="/l/auto-s/",
            country="NL",
            # Paid adverts fill all 167 pages of the full category: only brand pages reach the free ones.
            newest_scan="brand",
        ),
        MobileDeAdapter(),
        VroomAdapter(),
        ViaBovagAdapter(),
        AutoTrackAdapter(),
        FacebookMarketplaceApifyAdapter(
            token,
            limit,
            timeout,
            urls=settings.apify_marketplace_urls if settings is not None else "",
            monthly_budget_usd=budget,
            include_details=details,
        ),
        FacebookGroupsApifyAdapter(
            token,
            limit,
            timeout,
            urls=settings.apify_group_urls if settings is not None else "",
            monthly_budget_usd=budget,
        ),
    ]
    return {adapter.name: adapter for adapter in adapters}


def resolve_source_name(name: str) -> str:
    cleaned = name.strip().lower()
    return ALIASES.get(cleaned, cleaned)


def resolve_adapter(adapters: dict[str, SourceAdapter], name: str) -> SourceAdapter:
    key = resolve_source_name(name)
    adapter = adapters.get(key)
    if adapter is None:
        known = ", ".join(sorted(adapters))
        raise ValueError(f"unknown source '{name}' (known: {known})")
    return adapter
