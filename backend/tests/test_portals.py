import re

import pytest

from app.sources.portals import build_portals, price_of
from tests.test_web_search import bearer, make_client

PORTALS = build_portals()


def read(name, html, url="https://example.com/"):
    portal = PORTALS[name]
    return portal.parse_search_page(html, url, portal.default_country).listings


def test_each_site_gets_its_own_address():
    def page(name, query):
        return PORTALS[name].build_query_url(query)

    assert page("beautos", "volkswagen golf") == "https://beautos.be/fr/voitures/volkswagen/golf"
    assert page("beautos", "audi a3 2018") == "https://beautos.be/fr/voitures/audi/a3"
    assert page("beautos", "peugeot 208") == "https://beautos.be/fr/voitures/peugeot/208"
    assert page("autogids", "golf") == "https://www.autogids.be/model--volkswagen--golf/auto-kopen/tweedehands.html"
    assert page("autobild", "golf") == "https://gebrauchtwagen.autobild.de/a-z/vw/vw-golf/"
    assert page("automobile_it", "golf") == "https://www.automobile.it/vw-golf"
    assert page("standvirtual", "golf") == "https://www.standvirtual.com/carros/vw/golf"
    assert page("capcar", "audi") == "https://www.capcar.fr/voiture-occasion"
    assert page("soco", "audi") == ""
    # Nothing to open without a brand, and never a filter or sort parameter.
    for portal in PORTALS.values():
        assert portal.build_query_url("cabriolet pas cher") == ""
        assert "?" not in portal.build_query_url("bmw serie 3")


def test_an_advert_without_its_model_gets_the_one_of_the_page():
    html = """<main><div><a href="/detail-id--11737441--volkswagen-1-5-tsi-act-life/tweedehands.html">
        <h3>Volkswagen 1.5 TSI ACT Life</h3></a><span>17.299 €</span><span>09/2022</span><span>114.173 km</span>
        <span>Benzine</span><span>Handgeschakeld</span><span>130 pk</span></div></main>"""
    (advert,) = read("autogids", html, PORTALS["autogids"].build_query_url("golf"))
    assert advert.title == "Volkswagen Golf 1.5 TSI ACT Life"
    assert (advert.brand, advert.model, advert.year, advert.mileage_km) == ("Volkswagen", "Golf", 2022, 114_173)
    assert (advert.price, advert.fuel, advert.gearbox, advert.power_hp) == (17_299, "Essence", "Manuelle", 130)
    assert advert.url.startswith("https://www.autogids.be/detail-id--11737441")


def test_cards_are_split_by_their_link_and_sold_cars_left_out():
    ids = [f"{digit}4e22c84-63ab-409f-8b03-67fba617082c" for digit in "789"]
    html = f"""<script>var price = "1.000 €"</script><main><div class="grid">
      <div><div><span>13.490 €</span><span>199 €/mtl</span></div>
        <a href="/de/peugeot-2008/id/{ids[0]}/"><img src="https://img.example/a.jpg" alt=""><h3>Peugeot 2008</h3></a>
        <ul><li>2021</li><li>71.274 km</li><li>Benzin</li><li>Automatik</li></ul></div>
      <div><div><span>29.363 €</span><span>450 €/mtl</span></div>
        <a href="/de/tesla-model-3/id/{ids[1]}/"><h3>Model 3</h3></a>
        <ul><li>2022</li><li>40.000 km</li><li>Elektro</li></ul></div>
      <div><b>Verkauft</b><span>9.000 €</span><a href="/de/seat-ibiza/id/{ids[2]}/"><h3>Seat Ibiza</h3></a></div>
      <a href="http://169.254.169.254/de/x/id/{ids[2]}">5.000 €</a>
    </div></main>"""
    first, second = read("autohero_de", html, "https://www.autohero.com/de/auto/peugeot/")
    assert (first.title, first.price, first.year, first.mileage_km) == ("Peugeot 2008", 13_490, 2021, 71_274)
    assert (first.fuel, first.gearbox, first.image_url) == ("Essence", "Automatique", "https://img.example/a.jpg")
    assert (second.title, second.price, second.year, second.fuel) == ("Tesla Model 3", 29_363, 2022, "Électrique")


@pytest.mark.parametrize(
    ("text", "price"),
    [
        ("Al contado 10.790 € Financiado 9.790 € 145 €/mes", 10_790),
        ("19 950 €, était 21 500 €", 19_950),
        ("€22.750 €20.350 vanaf €450 per maand", 20_350),
        ("73.126 km € 18.950,-", 18_950),
        ("Prix sur demande, 450 € / mois", None),
    ],
)
def test_only_the_cash_price_is_kept(text, price):
    assert price_of(text) == price


def test_titles_written_for_a_picture_are_cleaned():
    html = """<main><div><a href="/coches-segunda-mano-ocasion/comprar-audi-a3-123"><h3>Audi A3 Sportback 1.4 TFSI 2016 |
        74.263km | 125CV |</h3></a><span>14.790 €</span></div>
        <div><a href="/coches-segunda-mano-ocasion/comprar-audi-a4-124"><img alt="Bild des Angebotes Audi A4 Avant"></a>
        <span>15.000 €</span><span>2019</span></div></main>"""
    first, second = read("clicars", html, "https://www.clicars.com/")
    assert (first.title, first.year, first.mileage_km) == ("Audi A3 Sportback 1.4 TFSI", 2016, 74_263)
    assert (second.title, second.model, second.year) == ("Audi A4 Avant", "A4 Avant", 2019)


def test_a_huge_page_stays_quick():
    import time

    advert = '<div><a href="/de/audi-a3/id/{:08d}-63ab-409f-8b03-67fba617082c/"><h3>Audi A3</h3></a><b>9.000 €</b></div>'
    html = "<main>" + "<script>" + "x" * 3_000_000 + "</script>" + "".join(map(advert.format, range(3_000)))
    started = time.monotonic()
    assert len(read("autohero_de", html, "https://www.autohero.com/")) == 40
    assert time.monotonic() - started < 5


def test_each_country_reads_only_its_own_sites(tmp_path, fixture_html):
    client, sites = make_client(tmp_path, fixture_html("classifieds.html"))
    with client:
        client.get("/v1/web/search?q=golf&market=BE", headers=bearer("pro"))
        assert any("autogids.be" in url for url in sites.opened)
        assert not any(re.search(r"\.(?:de|fr|it|es|pt)/", url) for url in sites.opened)
        sites.opened.clear()
        german = client.get("/v1/web/search?q=golf&country=DE", headers=bearer("pro")).json()
        assert {source["label"] for source in german["sources"]} == {"Autohero", "AUTO BILD"}
        assert len(sites.opened) == 2 and german["peers"] == []
        # With the resale country, its adverts come along to compare, but not as results.
        compared = client.get("/v1/web/search?q=golf&country=DE&market=BE", headers=bearer("pro")).json()
        assert compared["items"] == [] and compared["total"] == 0
        assert compared["peers"] and {item["country"] for item in compared["peers"]} == {"BE"}
        assert client.get("/v1/web/search?q=golf&country=DE&market=BE", headers=bearer("free")).json()["peers"] == []
        assert client.get("/v1/web/search?q=golf&country=US", headers=bearer("pro")).status_code == 422
