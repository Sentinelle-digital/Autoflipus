from __future__ import annotations

import json
import re
from functools import lru_cache
from pathlib import Path

from .normalize import clean_text, strip_accents

# Built from catalog/flipus_catalogue_vehicules.json. Keys are the brand names used in the
# 2ememain / 2dehands / Marktplaats category URLs; model names shared by two brands are left out.
_RESOURCE = Path(__file__).resolve().parent.parent / "resources" / "vehicle_brands.json"


def _norm(value: object) -> str:
    return re.sub(r"[^a-z0-9]+", " ", strip_accents(clean_text(value).lower())).strip()


@lru_cache
def _catalog() -> tuple[dict[str, str], dict[str, str]]:
    data = json.loads(_RESOURCE.read_text(encoding="utf-8"))
    brands = {name: slug for slug, names in data["brands"].items() for name in names}
    return brands, data["models"]


def _phrases(text: str) -> list[str]:
    words = _norm(text).split()
    return [" ".join(words[i : i + size]) for size in (3, 2, 1) for i in range(len(words) - size + 1)]


def brands_in(text: str) -> list[str]:
    """Brand slugs named in a search text, directly ("audi a3") or by a model ("golf 7 gti")."""
    brands, models = _catalog()
    phrases = _phrases(text)
    named = [brands[phrase] for phrase in phrases if phrase in brands]
    if not named:
        named = [models[phrase] for phrase in phrases if phrase in models]
    return list(dict.fromkeys(named))


def model_in(text: str) -> str:
    """Longest catalogue model named in an advert title ("golf gti"), or an empty text."""
    _, models = _catalog()
    return next((phrase for phrase in _phrases(text) if phrase in models), "")


def page_target(query: str) -> tuple[str, str]:
    """Brand and model of the page a site has for a typed search; the model can be empty."""
    brands = brands_in(query)
    if not brands:
        return "", ""
    model = model_in(query).partition(" ")[0]
    # "golf gti" has a page for "golf", but "classe a" has none for "classe".
    return brands[0], model if model and model_in(model) == model else ""


def alert_brands(rule: dict) -> list[str]:
    """Brand slugs an alert rule is about; empty when the rule is open to every brand."""
    return brands_in(clean_text(rule.get("brand"))) or brands_in(clean_text(rule.get("query")))
