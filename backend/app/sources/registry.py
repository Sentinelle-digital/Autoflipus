from __future__ import annotations

from .autoscout24 import AutoScout24Adapter
from .autotrack import AutoTrackAdapter
from .base import SourceAdapter
from .classifieds import ClassifiedsAdapter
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
}


def build_adapters() -> dict[str, SourceAdapter]:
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
        ),
        ClassifiedsAdapter(
            name="marktplaats",
            site_url="https://www.marktplaats.nl",
            search_path="/l/auto-s/",
            country="NL",
        ),
        MobileDeAdapter(),
        VroomAdapter(),
        ViaBovagAdapter(),
        AutoTrackAdapter(),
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
