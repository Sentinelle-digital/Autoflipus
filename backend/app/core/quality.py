"""Quality agent, rule part (server side).

Python port of the Android ``ListingQualityGuard``: removes what is not a vehicle for sale
(funerals, jobs, flats, pets, phones, "looking for"...), loose parts, rentals and monthly
prices, and clears impossible values. Doubtful listings are marked SUSPECT and kept.

Keep the word lists, decision order and thresholds in sync with
``app/src/main/java/.../domain/engine/ListingQualityGuard.kt``.
"""

from __future__ import annotations

import json
import logging
import os
import re
import unicodedata
from dataclasses import dataclass, field
from datetime import datetime, timezone
from enum import Enum
from functools import lru_cache
from pathlib import Path
from typing import Any

logger = logging.getLogger(__name__)


class QualityAction(str, Enum):
    KEEP = "KEEP"
    SUSPECT = "SUSPECT"
    REJECT = "REJECT"


@dataclass
class QualityVerdict:
    action: QualityAction
    reason: str = ""
    # Values to apply to the listing: impossible values cleared (None = cleared).
    fixes: dict[str, Any] = field(default_factory=dict)

    @property
    def rejected(self) -> bool:
        return self.action == QualityAction.REJECT


def fold(raw: str) -> str:
    """Lower-case, accent-free (same as the Kotlin ``fold``)."""
    normalized = unicodedata.normalize("NFD", (raw or "").lower())
    return "".join(c for c in normalized if not unicodedata.combining(c))


def _words_pattern(words: list[str]) -> str:
    alternatives = "|".join(re.escape(fold(word)).replace("\\ ", "\\s+") for word in words)
    return "(?<![a-z0-9])(?:" + alternatives + ")(?![a-z0-9])"


def _words_regex(words: list[str]) -> re.Pattern[str]:
    return re.compile(_words_pattern(words))


# Life events, religion, money offers, property, jobs, pets, other goods: never a vehicle ad.
OFF_TOPIC = [
    # death / family events
    "funerailles", "funeraille", "obseques", "deces", "condoleances", "enterrement", "inhumation", "rip",
    "repose en paix", "uitvaart", "begrafenis", "overlijden", "overleden", "beerdigung", "trauerfeier", "funeral",
    "funeral service", "funeraria", "entierro", "mariage", "huwelijk", "hochzeit", "anniversaire", "verjaardag",
    "bapteme", "naissance", "geboorte",
    # religion / charity
    "priere", "doua", "mosquee", "eglise", "zakat", "sadaqa", "cagnotte", "collecte de fonds", "gofundme",
    # money / scams
    "pret d argent", "pret entre particulier", "credit rapide", "bitcoin", "crypto", "forex", "trading",
    "investissement garanti", "gagnez de l argent", "travail a domicile", "lening", "geld lenen",
    # property / rooms
    "appartement", "studio a louer", "kot", "chambre a louer", "colocation", "maison a vendre", "maison a louer",
    "terrain a vendre", "te huur appartement", "huis te koop", "wohnung", "piso en alquiler",
    # jobs / services
    "offre d emploi", "emploi", "interim", "vacature", "we zoeken", "stellenangebot", "job",
    "chauffeur recherche", "cours particuliers", "demenagement", "verhuizing", "nettoyage", "coiffure",
    # animals
    "chiot", "chaton", "chien", "chat a donner", "perroquet", "hond", "puppy", "kitten", "katze", "hund",
    # lost / found
    "perdu", "trouve", "vermist", "gevonden", "vermisst",
    # other goods
    "iphone", "samsung galaxy", "playstation", "ps5", "ps4", "xbox", "nintendo", "poussette", "vetements", "robe",
    "parfum", "bijoux", "sneakers", "nike", "adidas",
]

# Wanted ads: a buyer asking, not a vehicle on sale.
WANTED = [
    "je cherche", "je recherche", "recherche une", "recherche un", "cherche voiture", "cherche une voiture",
    "cherche moto", "qui vend", "quelqu un vend", "a la recherche", "gezocht", "ik zoek", "zoek een", "zoekt",
    "suche", "ich suche", "gesucht", "busco", "se busca", "wanted", "looking for", "wtb", "achete toutes voitures",
    "rachat cash", "achat voiture cash", "koop alle auto", "kaufe alle autos", "we buy any car",
]

# Loose parts and gear: kept only when the ad is clearly a whole vehicle (year and km, real price).
PARTS = [
    "piece", "pieces", "piece detachee", "pieces detachees", "onderdelen", "onderdeel", "ersatzteile", "teile",
    "recambios", "jante", "jantes", "velgen", "felgen", "pneu", "pneus", "banden", "reifen", "neumaticos",
    "echappement", "pot d echappement", "uitlaat", "auspuff", "carenage", "kuip", "verkleidung",
    "retroviseur", "spiegel", "spiegelkap", "phare", "koplamp", "scheinwerfer", "pare choc", "bumper",
    "moteur seul", "bloc moteur", "motorblok", "boite de vitesse seule", "versnellingsbak", "turbo seul",
    "injecteur", "injecteurs", "calculateur", "batterie", "accu", "chargeur", "autoradio", "gps", "siege auto",
    "porte velo", "attache remorque", "trekhaak", "barres de toit", "coffre de toit", "housse", "bache", "tapis",
    "casque", "helm", "helmet", "blouson", "jas", "gants", "handschoenen", "bottes", "top case", "topkoffer",
    "valise", "sacoche", "antivol", "bequille", "carbon cover", "stickers", "kit deco", "miniature", "jouet",
    "speelgoed", "modelauto", "1 18", "1 43", "lego",
]

# Renting and monthly prices: not a purchase price.
RENT = [
    "a louer", "location courte duree", "location voiture", "en location", "te huur", "huren", "verhuur",
    "zu vermieten", "mieten", "alquiler", "rent a car", "for rent", "par jour", "per dag", "pro tag",
]
MONTHLY = [
    "par mois", "mensualite", "mensualites", "per maand", "maandelijks", "pro monat", "monatlich",
    "al mes", "leasing", "lease", "sans apport",
]

# Words that show the text speaks about a vehicle.
VEHICLE_WORDS = [
    "voiture", "auto", "vehicule", "moto", "scooter", "camionnette", "utilitaire", "camion", "fourgon", "break",
    "berline", "citadine", "suv", "4x4", "pick up", "cabriolet", "coupe", "monospace", "wagen", "fahrzeug",
    "pkw", "coche", "furgoneta", "motor", "bromfiets", "quad", "camping car", "mobilhome", "bestelwagen",
    "km", "kms", "kilometrage", "kilometerstand", "carpass", "car pass", "controle technique", "keuring",
    "diesel", "essence", "benzine", "hybride", "electrique", "boite auto", "automatique", "manuelle", "pk",
    "immatricul", "1ere main", "eerste eigenaar", "euro 5", "euro 6",
]

# Vehicle family keywords (condensed from the Android ``VehicleCategory`` lists): a hit means
# the text names a kind of vehicle or a well-known model.
CATEGORY_WORDS = [
    # city cars / saloons / estates / SUV / MPV / sport / convertible
    "citadine", "stadsauto", "kleinwagen", "clio", "208", "c3", "polo", "corsa", "fiesta", "yaris", "i10", "i20",
    "aygo", "107", "twingo", "panda", "micra", "swift", "fabia", "sedan", "limousine", "passat", "mondeo", "508",
    "talisman", "a4", "a6", "serie 3", "classe c", "c klasse", "3er", "octavia", "stationwagen", "kombi",
    "station wagon", "variant", "touring", "estate", "combi", "crossover", "qashqai", "tucson", "sportage", "3008",
    "tiguan", "kuga", "cr-v", "rav4", "duster", "captur", "c-hr", "x1", "q3", "macan", "mpv", "ruimtewagen",
    "scenic", "espace", "zafira", "touran", "berlingo", "caddy", "sharan", "galaxy", "gti", "r32", "mustang",
    "camaro", "supra", "gt86", "mx-5", "370z", "911", "boxster", "convertible", "roadster", "decapotable", "cabrio",
    "spider", "z4", "beetle",
    # vans / trucks / buses / campers / trailers / machines
    "van", "trafic", "transit", "sprinter", "crafter", "vivaro", "jumpy", "jumper", "ducato", "boxer", "kangoo",
    "vito", "doblo", "bestelbus", "bedrijfswagen", "transporter", "kastenwagen", "lieferwagen", "poids lourd",
    "tracteur routier", "semi-remorque", "vrachtwagen", "lkw", "lastwagen", "scania", "actros", "iveco", "daf",
    "camping-car", "motorhome", "van amenage", "caravane", "camper", "kampeerwagen", "wohnmobil", "autocaravana",
    "remorque", "porte-voiture", "porte voiture", "aanhanger", "anhanger", "remolque", "minibus", "autocar",
    "autobus", "tractopelle", "mini-pelle", "pelleteuse", "graafmachine", "minigraver", "bagger", "minibagger",
    "traktor", "tracteur agricole", "heftruck",
    # motorcycles
    "motocross", "enduro", "motorfiets", "motorrad", "motocicleta", "roller", "tmax", "t-max", "t max", "xmax",
    "mt-07", "mt-09", "mt-03", "mt07", "mt09", "cb500", "cb650", "hornet", "z900", "z650", "versys", "gsx",
    "v-strom", "duke", "vespa", "trike", "side-car", "sidecar", "africa twin", "tenere", "goldwing", "hayabusa",
    "ninja", "cbr", "panigale", "bonneville", "burgman", "pcx", "forza", "nmax", "x-adv", "xadv",
    # electric / hybrid / collection
    "elektrisch", "elektro", "hybrid", "phev", "plug-in", "tesla", "zoe", "leaf", "prius", "youngtimer",
    "oldtimer",
]

# Built-in brand list used when the vehicle catalogue is not shipped (Docker copies only backend/).
FALLBACK_BRANDS: dict[str, list[str]] = {
    "Abarth": [], "Alfa Romeo": ["Alfa"], "Aprilia": [], "Aston Martin": [], "Audi": [], "Bentley": [],
    "BMW": [], "BYD": [], "Cadillac": [], "Chevrolet": ["Chevy"], "Chrysler": [], "Citroen": ["Citroën"],
    "Cupra": [], "Dacia": [], "Daewoo": [], "Daihatsu": [], "DS": ["DS Automobiles"], "Ducati": [], "Ferrari": [],
    "Fiat": [], "Ford": [], "Harley-Davidson": ["Harley"], "Honda": [], "Hyundai": [], "Infiniti": [],
    "Isuzu": [], "Iveco": [], "Jaguar": [], "Jeep": [], "Kawasaki": [], "Kia": [], "KTM": [], "Kymco": [],
    "Lada": [], "Lamborghini": [], "Lancia": [], "Land Rover": ["Range Rover"], "Lexus": [], "Lotus": [],
    "Lynk & Co": ["Lynk"], "Maserati": [], "Mazda": [], "McLaren": [], "Mercedes-Benz": ["Mercedes", "Benz"],
    "MG": [], "Mini": [], "Mitsubishi": [], "Moto Guzzi": ["Guzzi"], "Nissan": [], "Opel": [], "Peugeot": [],
    "Piaggio": [], "Polestar": [], "Porsche": [], "Renault": [], "Rolls-Royce": [], "Royal Enfield": [],
    "Saab": [], "Seat": [], "Skoda": ["Škoda"], "Smart": [], "SsangYong": [], "Subaru": [], "Suzuki": [],
    "Tesla": [], "Toyota": [], "Triumph": [], "Vespa": [], "Volkswagen": ["VW"], "Volvo": [], "Yamaha": [],
}

# Brand names that are also common words: only trusted in very short texts (same as the app).
GENERIC_BRAND_WORDS = {"beta", "silence", "clever", "indian", "hobby", "mash", "concorde", "laika", "pilote", "challenger"}

SOCIAL_NETWORKS = {"FACEBOOK_GROUPE", "WHATSAPP", "TELEGRAM"}

_OFF_TOPIC_RE = _words_regex(OFF_TOPIC)
_WANTED_RE = _words_regex(WANTED)
_PARTS_RE = _words_regex(PARTS)
_RENT_RE = _words_regex(RENT)
_MONTHLY_RE = re.compile(
    r"(?:€|eur|euros?)\s*(?:/|par|per|pro|al)\s*(?:mois|m|maand|monat|mes)\b|" + _words_pattern(MONTHLY)
)
_VEHICLE_WORDS_RE = _words_regex(VEHICLE_WORDS)
_CATEGORY_RE = _words_regex(CATEGORY_WORDS)


def _compact(raw: str) -> str:
    return re.sub(r"[^a-z0-9]", "", fold(raw))


def _words(raw: str) -> list[str]:
    return [word for word in re.split(r"[^a-z0-9]+", fold(raw)) if word]


def _contains_phrase(text_words: list[str], phrase: str) -> bool:
    target = _compact(phrase)
    if not target:
        return False
    for start in range(len(text_words)):
        joined = ""
        for end in range(start, min(len(text_words), start + 5)):
            joined += text_words[end]
            if len(joined) > len(target):
                break
            if len(joined) == len(target):
                if joined == target:
                    return True
                break
    return False


def _catalogue_candidates() -> list[Path]:
    paths: list[Path] = []
    env = os.getenv("AUTOFLIP_VEHICLE_CATALOG_PATH", "").strip()
    if env:
        paths.append(Path(env))
    here = Path(__file__).resolve()
    for parent in here.parents[:5]:
        paths.append(parent / "catalog" / "flipus_catalogue_vehicules.json")
    return paths


@lru_cache(maxsize=1)
def brand_names() -> tuple[tuple[str, tuple[str, ...]], ...]:
    """(brand, names to match) from the vehicle catalogue, or the built-in list if missing."""
    brands: dict[str, set[str]] = {name: {name, *aliases} for name, aliases in FALLBACK_BRANDS.items()}
    for path in _catalogue_candidates():
        try:
            if not path.is_file():
                continue
            data = json.loads(path.read_text(encoding="utf-8"))
            for entry in data.get("brands") or []:
                name = str(entry.get("brand") or "").strip()
                if not name:
                    continue
                aliases = [str(a).strip() for a in (entry.get("aliases") or []) if str(a).strip()]
                aliases = [a for a in aliases if len(_compact(a)) >= 2 and _compact(a) not in GENERIC_BRAND_WORDS]
                brands.setdefault(name, {name}).update(aliases)
            break
        except Exception:  # a broken catalogue must never stop ingestion
            logger.warning("vehicle_catalogue_unreadable", extra={"event": "vehicle_catalogue_unreadable"})
            continue
    return tuple((name, tuple(sorted(names))) for name, names in sorted(brands.items()))


def find_brand(text: str) -> str | None:
    text_words = _words(text)
    for name, names in brand_names():
        for candidate in names:
            if _contains_phrase(text_words, candidate) and not (
                _compact(candidate) in GENERIC_BRAND_WORDS and len(text_words) > 2
            ):
                return name
    return None


def _has_category(text: str) -> bool:
    folded = fold(text)
    if not folded.strip():
        return False
    if _CATEGORY_RE.search(folded):
        return True
    return "elect" in folded or "hybr" in folded


@dataclass
class _View:
    title: str
    version: str
    summary: str
    brand: str
    year: int
    mileage_km: int
    price: float
    power_hp: int
    network: str


def _get(listing: Any, key: str) -> Any:
    if isinstance(listing, dict):
        return listing.get(key)
    return getattr(listing, key, None)


def _to_int(value: Any) -> int:
    try:
        return int(value or 0)
    except (TypeError, ValueError):
        return 0


def _to_float(value: Any) -> float:
    try:
        return float(value or 0.0)
    except (TypeError, ValueError):
        return 0.0


def _view(listing: Any) -> _View:
    extra = _get(listing, "extra")
    network = str(extra.get("network") or "") if isinstance(extra, dict) else ""
    return _View(
        title=str(_get(listing, "title") or ""),
        version=str(_get(listing, "version") or ""),
        summary=str(_get(listing, "description") or ""),
        brand=str(_get(listing, "brand") or ""),
        year=_to_int(_get(listing, "year")),
        mileage_km=_to_int(_get(listing, "mileage_km")),
        price=_to_float(_get(listing, "price")),
        power_hp=_to_int(_get(listing, "power_hp")),
        network=network.strip().upper(),
    )


def is_social(listing: Any) -> bool:
    return _view(listing).network in SOCIAL_NETWORKS


def fix_impossible_values(view: _View, current_year: int) -> dict[str, Any]:
    """Fields to clear (set to None) because no real ad can have them."""
    fixes: dict[str, Any] = {}
    if view.year != 0 and not (1950 <= view.year <= current_year + 1):
        view.year = 0
        fixes["year"] = None
    if not (0 <= view.mileage_km <= 1_500_000):
        view.mileage_km = 0
        fixes["mileage_km"] = None
    if view.price > 3_000_000.0 or view.price < 0.0:
        view.price = 0.0
        fixes["price"] = None
    if not (0 <= view.power_hp <= 2000):
        view.power_hp = 0
        fixes["power_hp"] = None
    return fixes


def _clearly_a_vehicle(view: _View) -> bool:
    return 1950 <= view.year <= 2035 and view.mileage_km > 0 and view.price >= 500.0


def _has_vehicle_signal(view: _View) -> bool:
    text = f"{view.title} {view.summary}"
    if find_brand(f"{view.brand} {view.title}") is not None:
        return True
    if _has_category(text):
        return True
    if view.mileage_km > 0 or 1950 <= view.year <= 2035:
        return True
    return bool(_VEHICLE_WORDS_RE.search(fold(text)))


def check(listing: Any, current_year: int | None = None) -> QualityVerdict:
    """Verdict for a ``Listing`` model or a stored listing dict."""
    year_now = current_year or datetime.now(timezone.utc).year
    view = _view(listing)
    fixes = fix_impossible_values(view, year_now)
    title = fold(view.title)
    text = fold(f"{view.title} {view.version} {view.summary}")
    social = view.network in SOCIAL_NETWORKS

    def verdict(action: QualityAction, reason: str = "") -> QualityVerdict:
        return QualityVerdict(action, reason, fixes)

    if _WANTED_RE.search(title) or (social and _WANTED_RE.search(text) and not _clearly_a_vehicle(view)):
        return verdict(QualityAction.REJECT, "Demande d'achat, pas une annonce de vente")
    hit = _OFF_TOPIC_RE.search(text)
    if hit:
        word = hit.group(0).strip()
        vehicle = find_brand(f"{view.brand} {view.title}") is not None and _clearly_a_vehicle(view)
        if not vehicle:
            return verdict(QualityAction.REJECT, f"Hors sujet (« {word} »), pas un véhicule")
        return verdict(QualityAction.SUSPECT, f"Mot hors sujet « {word} » dans une annonce de véhicule")
    hit = _PARTS_RE.search(title)
    if hit and not _clearly_a_vehicle(view) and view.price < 2500.0:
        reason = f"Pièce ou accessoire (« {hit.group(0).strip()} »), pas un véhicule entier"
        # Cheap and without mileage: a part. Otherwise doubtful.
        if view.price < 800.0 and view.mileage_km == 0:
            return verdict(QualityAction.REJECT, reason)
        return verdict(QualityAction.SUSPECT, reason)
    if _RENT_RE.search(text) and 1.0 <= view.price <= 1499.0:
        return verdict(QualityAction.REJECT, "Location, pas une vente")
    if _MONTHLY_RE.search(text) and 1.0 <= view.price <= 1499.0:
        return verdict(QualityAction.REJECT, "Mensualité de leasing / crédit, pas un prix de vente")
    if not _has_vehicle_signal(view):
        if social:
            return verdict(QualityAction.REJECT, "Aucun véhicule reconnu dans ce message")
        return verdict(QualityAction.SUSPECT, "Aucun véhicule reconnu")
    # Inconsistent figures: kept but flagged.
    if 1.0 <= view.price <= 299.0:
        return verdict(QualityAction.SUSPECT, f"Prix anormalement bas ({int(view.price)} €)")
    if view.year >= year_now - 1 and view.mileage_km > 150_000:
        return verdict(QualityAction.SUSPECT, "Kilométrage incohérent pour l'année")
    if 1950 <= view.year <= year_now - 6 and 1 <= view.mileage_km <= 999:
        return verdict(QualityAction.SUSPECT, f"Kilométrage incohérent ({view.mileage_km} km pour {view.year})")
    return verdict(QualityAction.KEEP)


def reason_key(reason: str) -> str:
    """Short grouping key for summaries ("Hors sujet (« rip »)..." -> "Hors sujet")."""
    return re.split(r"\s*[(«]", reason, maxsplit=1)[0].strip() or reason
