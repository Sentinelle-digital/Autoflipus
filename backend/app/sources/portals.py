"""Sites read only for a search in the web app, never by the minute-by-minute watch.

Same sites and same reading rules as OpenPortalSources.kt in the Android app: only brand and model
pages that robots.txt leaves open, one page per search, and no way around a refusal.
"""

from __future__ import annotations

import hashlib
import re
from collections.abc import Callable
from dataclasses import dataclass
from urllib.parse import urlsplit

from bs4 import BeautifulSoup, Tag

from ..core.normalize import absolute_url, clean_text, derive_version, strip_accents
from ..core.vehicle_brands import brands_in, model_in, page_target
from ..models import Listing, ParseResult
from .base import SourceAdapter

MAX_PER_PAGE = 40
# The server has 256 MB: scripts and drawings are cut before the page is read, then its length.
_HEAVY = re.compile(r"<(script|style|svg|noscript|template)\b.*?</\1\s*>|<!--.*?-->", re.S | re.I)
MAX_HTML = 1_500_000

_AMOUNT = r"\d{1,3}(?:[ .,']\d{3})+|\d{3,7}"
_PRICE = re.compile(
    rf"(?<![\d.,])(?:€\s*({_AMOUNT})(?!\d)|({_AMOUNT})(?:,\d{{2}})?\s*(?:€|EUR\b|euros?\b|,-))", re.I
)
_MONTHLY_AFTER = re.compile(
    r"^(?:,-|,\d{2})?\s*\*?\s*(?:€\s*)?(?:/|par|per|por|pro|al|im)?\s*"
    r"(?:mois|mes\b|mês|mese\b|mtl|monat|maand|mnd|p\.?\s?m\b)"
)
_CASH_BEFORE = re.compile(r"contado|comptant|cash|contant|pronto pagamento")
_OTHER_AMOUNT_BEFORE = re.compile(
    r"financ|était|etait|ancien|au lieu|antes|statt|\bwas\b|\buvp\b|\bpvp\b|nieuwprijs|acompte|entrada|anticipo"
    r"|\brata\b|listino"
)
_KM = re.compile(r"(?<![\d.,])(\d{1,3}(?:[ .,']\d{3})+|\d{1,7})\s*km\b(?!\s*/)", re.I)
_YEAR_VALUE = r"(19[5-9]\d|20[0-3]\d)"
_YEAR = re.compile(rf"(?<![\d.,]){_YEAR_VALUE}(?![\d.,]*\d|\s*km)")
_YEAR_ONLY = re.compile(rf"(?:\d{{1,2}}\s?[-/.]\s?)?{_YEAR_VALUE}")
_GONE = re.compile(
    r"(?:vendue?|verkocht|vendid[oa]|vendut[oa]|verkauft|réservée?|reservado|gereserveerd|reserviert|prenotat[oa])\s*!?",
    re.I,
)
_POWER = re.compile(r"\b(\d{2,3})\s*(?:ch|cv|hp|pk|ps)\b", re.I)
# First match wins: "Hybride essence" is a hybrid.
_FUELS = (
    ("Hybride", re.compile(r"\b(?:hybrid\w*|hibrid\w*|ibrid\w*|phev|plug-?in)\b")),
    ("Électrique", re.compile(r"\b(?:electri\w*|elektr\w*|elettric\w*|eletric\w*)\b")),
    ("GPL", re.compile(r"\b(?:lpg|gpl|glp|cng|gnv|gnc|metano|erdgas|autogas)\b")),
    ("Diesel", re.compile(r"\b(?:diesel|gazole|gasoleo|gasoil)\b")),
    ("Essence", re.compile(r"\b(?:essence|benzine?|benzina|gasolina|petrol)\b")),
)
_GEARBOXES = (
    ("Automatique", re.compile(r"\b(?:automati\w*|automaat|dsg|s-tronic|steptronic)\b")),
    ("Manuelle", re.compile(r"\b(?:manuell?e?s?|manual|manuale|handgeschakeld|schaltgetriebe|schaltung)\b")),
)


def price_of(text: str) -> float | None:
    """Cash price of a card: no monthly payment, financed price or old price."""
    amounts: list[tuple[float, str]] = []
    for match in _PRICE.finditer(text):
        value = float(re.sub(r"\D", "", match.group(1) or match.group(2)))
        if not 400 <= value <= 3_000_000 or _MONTHLY_AFTER.match(text[match.end() : match.end() + 14].lower()):
            continue
        # Only the words between the previous amount and this one describe this one.
        amounts.append((value, text[max(0, match.start() - 26) : match.start()].rpartition("€")[2].lower()))
    for value, before in amounts:
        if _CASH_BEFORE.search(before):
            return value
    current = [value for value, before in amounts if not _OTHER_AMOUNT_BEFORE.search(before)]
    return min((value for value in current if value >= max(current) * 0.4), default=None)


def _year_of(leaves: list[str], text: str, titles: list[str]) -> int | None:
    for leaf in leaves:
        if match := _YEAR_ONLY.fullmatch(leaf):
            return int(match.group(1))
    rest = _PRICE.sub(" ", text)
    for title in filter(None, titles):
        rest = rest.replace(title, " ")
    match = _YEAR.search(rest)
    return int(match.group(1)) if match else None


def _word(rules: tuple[tuple[str, re.Pattern[str]], ...], text: str) -> str:
    return next((name for name, pattern in rules if pattern.search(text)), "")


def _title_from_url(url: str) -> str:
    path = urlsplit(url).path.strip("/")
    part = path.partition("/id/")[0].rpartition("/")[2] if "/id/" in path else path.rpartition("/")[2]
    words = " ".join(path.split("/")[2:5]) if part.isdigit() else part
    return re.sub(r"[-_]+", " ", words).removeprefix("comprar ").strip().capitalize()


class PortalAdapter(SourceAdapter):
    min_interval_seconds = 3.0

    def __init__(
        self,
        name: str,
        label: str,
        country: str,
        site_url: str,
        advert: str,
        page: Callable[[str, str], str],
        *,
        seller_type: str = "DEALER",
        title_omits_model: bool = False,
    ):
        self.name = name
        self.label = label
        self.countries = (country,)
        self.default_country = country
        self.site_url = site_url
        # Matches the address of one advert, never a brand or model page.
        self._advert = re.compile(advert, re.I)
        self._page = page
        self._seller_type = seller_type
        # Its model pages show the version without the model ("Volkswagen 1.5 TSI Life").
        self._title_omits_model = title_omits_model

    def build_search_url(self, country: str, page: int = 1) -> str:
        return self.site_url

    def build_query_url(self, query: str) -> str:
        brand, model = page_target(query)
        return self._page(brand, model) if brand else ""

    def parse_search_page(self, html: str, url: str, country: str) -> ParseResult:
        soup = BeautifulSoup(_HEAVY.sub(" ", html)[:MAX_HTML], "html.parser")
        page_model = self._model_of_page(url)
        listings = []
        for advert_url, card in self._cards(soup, url):
            listing = self._listing(advert_url, card, page_model)
            if listing is not None:
                listings.append(listing)
            if len(listings) >= MAX_PER_PAGE:
                break
        return ParseResult(listings=listings, has_next=False)

    def _model_of_page(self, url: str) -> str:
        if not self._title_omits_model:
            return ""
        model = model_in(url)
        return model.title() if model and brands_in(url) else ""

    def _cards(self, soup: BeautifulSoup, page_url: str) -> list[tuple[str, Tag]]:
        """One element per advert: the largest one around its link that holds no other advert."""
        links: list[tuple[str, Tag]] = []
        inside: dict[int, set[str]] = {}
        for link in soup.find_all("a", href=True):
            url = absolute_url(page_url, link["href"]).partition("?")[0].partition("#")[0]
            if not url.startswith("https://") or not self._advert.search(url):
                continue
            links.append((url, link))
            for element in (link, *link.parents):
                inside.setdefault(id(element), set()).add(url)
        cards: dict[str, Tag] = {}
        for url, link in links:
            if url in cards:
                continue
            card = link
            for parent in link.parents:
                if parent.name in ("[document]", "html", "body", "main") or len(inside[id(parent)]) > 1:
                    break
                card = parent
            cards[url] = card
        return list(cards.items())

    def _listing(self, url: str, card: Tag, page_model: str) -> Listing | None:
        leaves = [clean_text(text) for text in card.stripped_strings]
        text = " ".join(leaves)
        price = price_of(text)
        if price is None or any(_GONE.fullmatch(leaf) for leaf in leaves):
            return None

        heading = next((h for h in card.find_all(re.compile("^h[1-5]$")) if len(h.get_text(strip=True)) >= 3), None)
        if heading is not None:
            raw_title = clean_text(heading.get_text(" ", strip=True))
        else:
            named = [clean_text(link.get("title")) for link in card.find_all("a", title=True)]
            named += [alt for image in card.find_all("img", alt=True) if len(alt := clean_text(image["alt"])) >= 6]
            raw_title = next((name for name in named if len(name) >= 4), _title_from_url(url))
        sibling = heading.find_next_sibling() if heading is not None else None
        subtitle = clean_text(sibling.get_text(" ", strip=True)) if sibling is not None else ""
        if not 3 <= len(subtitle) <= 140 or "€" in subtitle or _KM.search(subtitle):
            subtitle = ""

        # "3008 GT Line" alone does not name the brand: the address of the advert does.
        in_title = brands_in(f"{raw_title} {subtitle}")
        slug = next(iter(in_title or brands_in(_title_from_url(url))), "")
        brand = slug.replace("-", " ").title() if len(slug) > 3 else slug.upper()
        title = raw_title
        if brand and not any(strip_accents(word) in strip_accents(title.lower()) for word in (slug, slug.split("-")[0], "vw")):
            title = f"{brand} {title}"
        if page_model and page_model.lower() not in title.lower():
            first, _, rest = title.partition(" ")
            title = f"{first} {page_model} {rest}".strip()
        if len(title) < 4:
            return None

        distances = (int(re.sub(r"\D", "", match.group(1))) for match in _KM.finditer(text))
        plain = strip_accents(text.lower())
        power = _POWER.search(text)
        images = (
            absolute_url(url, image.get("src") or "") if not (image.get("src") or "").startswith("data:")
            else absolute_url(url, image.get("data-src") or "")
            for image in card.find_all("img")
        )
        model = model_in(f"{title} {subtitle}")
        return Listing(
            source=self.name,
            source_listing_id=hashlib.sha256(url.encode()).hexdigest()[:16],
            country=self.default_country,
            url=url,
            title=title[:160],
            brand=brand,
            model=model.title(),
            version=derive_version(title, brand, model, explicit=subtitle),
            year=_year_of(leaves, text, [raw_title, subtitle]),
            mileage_km=next((km for km in distances if 1 <= km <= 1_500_000), None),
            price=price,
            currency="EUR",
            fuel=_word(_FUELS, plain),
            gearbox=_word(_GEARBOXES, plain),
            power_hp=int(power.group(1)) if power else None,
            seller_type=self._seller_type,
            image_url=next(
                (image for image in images if image.startswith("https://") and not re.search(r"\.svg|logo|icon", image, re.I)),
                "",
            ),
            description=subtitle,
        )


@dataclass(frozen=True)
class _Pages:
    """`{b}` and `{m}` are the brand and model; `names` holds the brands a site writes its own way."""

    brand: str
    model: str = ""
    names: tuple[tuple[str, str], ...] = ()

    def __call__(self, brand: str, model: str) -> str:
        brand = dict(self.names).get(brand, brand)
        return (self.model if model and self.model else self.brand).format(b=brand, m=model)


_VW = (("volkswagen", "vw"),)
_SHORT = (*_VW, ("mercedes-benz", "mercedes"))
_MERCEDES = (("mercedes-benz", "mercedes"),)
_SOCO = {"bmw": "bmw-4", "peugeot": "peugeot-22", "renault": "renault-23", "volkswagen": "volkswagen-28"}


def _tree(base: str, names: tuple[tuple[str, str], ...] = (), end: str = "") -> _Pages:
    return _Pages(f"{base}/{{b}}{end}", f"{base}/{{b}}/{{m}}{end}", names)


def build_portals() -> dict[str, PortalAdapter]:
    unknown = {"seller_type": "UNKNOWN"}
    portals = [
        PortalAdapter(
            "beautos", "BeAutos", "BE", "https://beautos.be", r"/(?:fr|nl)/(?:offre|aanbod)/[a-z0-9\-]+-\d+",
            _tree("https://beautos.be/fr/voitures", (("ds", "ds-automobiles"),)),
        ),
        PortalAdapter(
            "dex", "Dex", "BE", "https://www.dex.be", r"/fr/voiture/[^?#]+/\d{4,}(?:/|$)",
            lambda brand, _: f"https://www.dex.be/fr/voitures/merk/{brand.upper()}",
        ),
        PortalAdapter(
            "autogids", "AutoGids", "BE", "https://www.autogids.be", r"/detail-id--\d+--[^/]*/tweedehands\.html",
            _Pages(
                "https://www.autogids.be/merk--{b}/auto-kopen/tweedehands.html",
                "https://www.autogids.be/model--{b}--{m}/auto-kopen/tweedehands.html",
            ),
            title_omits_model=True, **unknown,
        ),
        PortalAdapter(
            "autotrends", "AutoTrends", "BE", "https://www.autotrends.be",
            r"/voiture-occasion-belgique/auto/.*-vente-\d+",
            _Pages("https://www.autotrends.be/fr/occasions/voiture-occasion-belgique/auto/{b}"), **unknown,
        ),
        PortalAdapter(
            "soco", "Soco", "BE", "https://soco.be", r"/fr/voiture/(?!modele/)[a-z0-9\-]+/[a-z0-9\-]+/[a-z0-9]+$",
            lambda brand, _: f"https://soco.be/fr/voiture/modele/{_SOCO[brand]}" if brand in _SOCO else "",
        ),
        PortalAdapter(
            "autokopen", "Autokopen.nl", "NL", "https://autokopen.nl", r"/auto/detail/[a-z0-9\-]+-\d{5,}",
            _tree("https://autokopen.nl/auto"),
        ),
        PortalAdapter(
            "autotrader_nl", "AutoTrader", "NL", "https://www.autotrader.nl", r"/voertuig/[^/]+/[0-9a-f\-]{36}",
            _tree("https://www.autotrader.nl/auto"),
        ),
        PortalAdapter(
            "annonces_automobile", "Annonces-Automobile", "FR", "https://www.annonces-automobile.com",
            r"annonces-automobile\.com/d/\d{5,}",
            _Pages(
                "https://www.annonces-automobile.com/l-b/{b}", "https://www.annonces-automobile.com/l-bm/{b}/{m}"
            ),
            **unknown,
        ),
        PortalAdapter(
            "capcar", "CapCar", "FR", "https://www.capcar.fr", r"/voiture-occasion/[a-z0-9\-]+-r\d{5,}",
            _Pages("https://www.capcar.fr/voiture-occasion", "https://www.capcar.fr/voiture-occasion/modele/{b}-{m}"),
        ),
        PortalAdapter(
            "elite_auto", "Elite Auto", "FR", "https://www.elite-auto.fr", r"/occasion/[^/]+/[^/]+/[^/]+/\d{4,}",
            _Pages(
                "https://www.elite-auto.fr/occasion/type-particulier/marque-{b}",
                "https://www.elite-auto.fr/occasion/{b}/{m}", _MERCEDES,
            ),
        ),
        PortalAdapter(
            "bymycar", "ByMyCar", "FR", "https://www.bymycar.fr", r"/[a-z0-9\-]+-occasion-\d{4}-[a-z0-9\-]+-\d{5,}",
            _tree("https://www.bymycar.fr/voiture-occasion"),
        ),
        PortalAdapter(
            "watchmycar", "WatchMyCar", "FR", "https://www.watchmycar.fr",
            r"/annonce-voitures-occasion/[^/]+/[^/]+/\d{4}/[^/]+-\d+",
            _tree("https://www.watchmycar.fr/annonce-voitures-occasion"), **unknown,
        ),
        PortalAdapter(
            "autohero_de", "Autohero", "DE", "https://www.autohero.com", r"/de/[^/]+/id/[0-9a-f\-]{36}",
            _Pages("https://www.autohero.com/de/auto/{b}/", "https://www.autohero.com/de/auto/{b}-{m}/"),
        ),
        PortalAdapter(
            # The adverts of this market open on mobile.de.
            "autobild", "AUTO BILD", "DE", "https://gebrauchtwagen.autobild.de",
            r"suchen\.mobile\.de/auto-inserat/.+/\d+\.html",
            _Pages(
                "https://gebrauchtwagen.autobild.de/a-z/{b}/", "https://gebrauchtwagen.autobild.de/a-z/{b}/{b}-{m}/",
                _SHORT,
            ),
            **unknown,
        ),
        PortalAdapter(
            "autohaus24", "Autohaus24", "DE", "https://www.autohaus24.de", r"/gebrauchtwagen/cars/\d+",
            _tree("https://www.autohaus24.de/gebrauchtwagen/lst", _SHORT),
        ),
        PortalAdapter(
            "dasweltauto", "Das WeltAuto", "AT", "https://www.dasweltauto.at", r"dasweltauto\.at/vehicle/\d+",
            _Pages("https://www.dasweltauto.at/s/{b}", "https://www.dasweltauto.at/s/{b}/{b}-{m}", _SHORT),
        ),
        PortalAdapter(
            "clicars", "Clicars", "ES", "https://www.clicars.com",
            r"/coches-segunda-mano-ocasion/comprar-[a-z0-9\-]+-\d+",
            _Pages("https://www.clicars.com/coches-segunda-mano-ocasion/{b}"),
        ),
        PortalAdapter(
            "flexicar", "Flexicar", "ES", "https://www.flexicar.es", r"/coches-ocasion/[a-z0-9\-]+_\d+",
            _Pages("https://www.flexicar.es/{b}/segunda-mano/"),
        ),
        PortalAdapter(
            "ocasionplus", "OcasionPlus", "ES", "https://www.ocasionplus.com",
            r"/coches-segunda-mano/[a-z0-9\-]+-con-\d+km-\d{4}-[a-z0-9]+",
            _tree("https://www.ocasionplus.com/coches-segunda-mano"),
        ),
        PortalAdapter(
            "carnovo", "Carnovo", "ES", "https://carnovo.com", r"/es/stock/[^/]+/[^/]+/[0-9a-f\-]{36}",
            _tree("https://carnovo.com/es/stock"),
        ),
        PortalAdapter(
            "rmotion", "R Motion", "ES", "https://www.rmotion.es", r"/coches-ocasion/[^/]+/[^/]+/[^/]+-\d{8,}",
            _tree("https://www.rmotion.es/coches-ocasion", end="/"),
        ),
        PortalAdapter(
            "quattroruote", "Quattroruote", "IT", "https://www.quattroruote.it",
            r"/auto-usate/annuncio/[a-z0-9\-]+-\d{6,}",
            _Pages(
                "https://www.quattroruote.it/auto-usate/annunci/marca-{b}",
                "https://www.quattroruote.it/auto-usate/annunci/marca-{b}/modello-{m}", _MERCEDES,
            ),
            **unknown,
        ),
        PortalAdapter(
            "brumbrum", "BrumBrum", "IT", "https://www.brumbrum.it", r"/auto/usata/[^/]+/[^/]+/BR\d+",
            _tree("https://www.brumbrum.it/auto/usata"),
        ),
        PortalAdapter(
            "automobile_it", "Automobile.it", "IT", "https://www.automobile.it",
            r"automobile\.it/[a-z0-9\-]+/\d{8,}",
            _Pages("https://www.automobile.it/{b}", "https://www.automobile.it/{b}-{m}", _SHORT), **unknown,
        ),
        PortalAdapter(
            "autosupermarket", "AutoSuperMarket", "IT", "https://autosupermarket.it",
            r"/annunci/[a-z0-9\-]+-[0-9a-f]{16}$", _tree("https://autosupermarket.it/auto-usate"),
        ),
        PortalAdapter(
            "motorionline", "Motorionline", "IT", "https://annunci.motorionline.com",
            r"annunci\.motorionline\.com/scheda/\d+/", _Pages("https://annunci.motorionline.com/{b}.html"),
        ),
        PortalAdapter(
            "standvirtual", "Standvirtual", "PT", "https://www.standvirtual.com",
            r"/carros/anuncio/[^/]+-ID[0-9A-Za-z]+\.html", _tree("https://www.standvirtual.com/carros", _VW), **unknown,
        ),
        PortalAdapter(
            "automoto_pt", "Auto Moto", "PT", "https://auto.moto.pt", r"auto\.moto\.pt/carros/.+/\d{6,}$",
            _tree("https://auto.moto.pt/carros", _VW), **unknown,
        ),
    ]
    return {portal.name: portal for portal in portals}
