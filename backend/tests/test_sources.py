from app.sources.registry import build_adapters, resolve_adapter


def test_autoscout24_builds_country_urls_and_parses_next_data(fixture_html):
    adapters = build_adapters()
    adapter = adapters["autoscout24"]
    assert adapter.build_search_url("BE") == (
        "https://www.autoscout24.be/fr/lst?atype=C&cy=B&desc=0&sort=standard"
        "&source=listpage&ustate=N%2CU"
    )
    assert "autoscout24.de/de/lst?" in adapter.build_search_url("DE")
    assert "cy=N" in adapter.build_search_url("NL")
    assert "page=2" in adapter.build_search_url("FR", page=2)

    result = adapter.parse_search_page(
        fixture_html("autoscout24_be.html"),
        "https://www.autoscout24.be/fr/lst?atype=C",
        "BE",
    )
    assert result.has_next is True
    assert len(result.listings) == 2
    first = result.listings[0]
    assert first.source == "autoscout24"
    assert first.source_listing_id == "as24-1"
    assert first.brand == "Citroën"
    assert first.model == "C3"
    assert first.version == "1.2 PureTech Exclusive"
    assert first.title == "Citroën C3 1.2 PureTech Exclusive"
    assert first.images == ["https://img.example/as24-1.jpg"]
    assert first.equipment == ["Garantie", "navigation"]
    assert isinstance(first.extra.get("raw"), dict)
    assert first.price == 4190.0
    assert first.mileage_km == 86070
    assert first.year == 2016
    assert first.fuel == "Essence"
    assert first.gearbox == "Manuelle"
    assert first.location == "1730 Asse"
    assert first.seller_type == "Dealer"
    assert first.seller_name == "Fnauto"
    assert first.seller_phone == "+32465817484"
    assert first.url == "https://www.autoscout24.be/fr/offres/citroen-c3-c3-1-2-puretech-exclusive-as24-1"
    second = result.listings[1]
    assert second.price == 21350.0
    assert second.fuel == "Diesel"
    assert second.gearbox == "Automatique"
    assert second.seller_name == "Jan"


def test_classifieds_adapters_parse_2dehands_2ememain_and_marktplaats(fixture_html):
    adapters = build_adapters()
    two_dehands = adapters["2dehands"]
    two_ememain = adapters["2ememain"]
    marktplaats = adapters["marktplaats"]

    assert two_dehands.build_search_url("BE") == "https://www.2dehands.be/l/auto-s/"
    assert two_dehands.build_search_url("BE", page=2) == "https://www.2dehands.be/l/auto-s/p/2/"
    assert two_ememain.build_search_url("BE") == "https://www.2ememain.be/l/autos/"
    assert marktplaats.build_search_url("NL") == "https://www.marktplaats.nl/l/auto-s/"
    assert marktplaats.countries == ("NL",)
    assert not two_dehands.supports("NL")

    html = fixture_html("classifieds.html")
    for name, country in (("2dehands", "BE"), ("2ememain", "BE"), ("marktplaats", "NL")):
        adapter = adapters[name]
        result = adapter.parse_search_page(html, adapter.build_search_url(country), country)
        assert result.has_next is True, name
        assert len(result.listings) == 2, name
        first = result.listings[0]
        assert first.source == name
        assert first.country == country
        assert first.source_listing_id == "m2478674161"
        assert first.title == "Ford Focus Clipper 1.0 Ecoboost Business Class+"
        assert first.brand == "Ford"
        assert first.model == "Focus"
        assert first.version == "Clipper 1.0 Ecoboost Business Class+"
        assert first.images[0] == "https://images.example/ford-medium.jpg"
        assert "https://images.example/ford.jpg" in first.images
        assert isinstance(first.extra.get("raw"), dict)
        assert first.price == 4600.0
        assert first.mileage_km == 169628
        assert first.year == 2016
        assert first.fuel == "Essence"
        assert first.gearbox == "Manuelle"
        assert first.body_type == "Break"
        assert first.location == "Aalst"
        assert first.seller_name == "Elsie Chevalier"
        assert first.url.startswith(f"{adapter.site_url}/v/")
        assert first.image_url == "https://images.example/ford-medium.jpg"
        # MIN_BID (bidding) listings keep their starting price.
        assert result.listings[1].price == 1200.0
        assert result.listings[1].year == 1998


def test_mobilede_parses_generic_next_data_listing(fixture_html):
    adapter = build_adapters()["mobilede"]
    assert "pageNumber=2" in adapter.build_search_url("DE", page=2)
    result = adapter.parse_search_page(
        fixture_html("mobilede.html"),
        "https://suchen.mobile.de/fahrzeuge/search.html?pageNumber=1",
        "DE",
    )
    assert result.has_next is True
    assert len(result.listings) == 1
    listing = result.listings[0]
    assert listing.source == "mobilede"
    assert listing.source_listing_id == "123456789"
    assert listing.title == "Volkswagen Golf 1.5 TSI Life"
    assert listing.brand == "Volkswagen"
    assert listing.model == "Golf"
    assert listing.version == "1.5 TSI Life"
    assert listing.image_url
    assert listing.images == [listing.image_url]
    assert isinstance(listing.extra.get("raw"), dict)
    assert listing.price == 18500.0
    assert listing.mileage_km == 74000
    assert listing.year == 2020
    assert listing.fuel == "Essence"
    assert listing.gearbox == "Manuelle"
    assert listing.location == "Berlin"
    assert listing.seller_name == "Autohaus Mitte"
    assert listing.seller_type == "Dealer"
    assert listing.url == "https://suchen.mobile.de/fahrzeuge/details.html?id=123456789"
    assert listing.description == "Unfallfrei, Scheckheftgepflegt"


def test_vroom_parses_html_cards(fixture_html):
    adapter = build_adapters()["vroom"]
    assert adapter.build_search_url("BE") == "https://www.vroom.be/fr/offres/voitures-occasion"
    assert adapter.build_search_url("BE", page=2).endswith("?page=2")

    result = adapter.parse_search_page(
        fixture_html("vroom.html"),
        "https://www.vroom.be/fr/offres/voitures-occasion",
        "BE",
    )
    assert result.has_next is False
    assert len(result.listings) == 2
    first = result.listings[0]
    assert first.source == "vroom"
    assert first.source_listing_id == "317839526"
    assert first.title == "Audi Q2"
    assert first.brand == "Audi"
    assert first.model == "Q2"
    assert first.price == 19950.0
    assert first.mileage_km == 33949
    assert first.year == 2020
    assert first.fuel == "Essence"
    assert first.gearbox == "Manuelle"
    assert first.description == "30 TFSI (EU6d-TEMP)"
    assert first.version == "30 TFSI (EU6d-TEMP)"
    assert first.images == ["https://img.example/audi-q2.jpg"]
    assert first.extra["subtitle"] == "30 TFSI (EU6d-TEMP)"
    assert first.seller_name == "Autobedrijf Deckx-Team NV - Audi Turnhout"
    assert first.image_url == "https://img.example/audi-q2.jpg"
    assert first.url == (
        "https://www.vroom.be/fr/voitures-occasion/"
        "audi-q2-30-tfsi-eu6d-temp-audi-q2-n-2fa-317839526"
    )
    second = result.listings[1]
    assert second.price == 32995.0
    assert second.mileage_km == 2500
    assert second.year == 2025
    assert second.gearbox == "Automatique"
    assert second.seller_name == "Dex Hooglede"


def test_classifieds_skips_listings_without_detail_url(fixture_html):
    base_html = fixture_html("classifieds.html")
    detail_url = "/v/auto-s/ford/m2478674161-ford-focus-clipper"
    assert f'"vipUrl":"{detail_url}"' in base_html
    variants = (
        base_html.replace(f'"vipUrl":"{detail_url}",', ""),
        base_html.replace(f'"{detail_url}"', '"/l/auto-s/"'),
    )
    for name, country in (("2dehands", "BE"), ("2ememain", "BE"), ("marktplaats", "NL")):
        adapter = build_adapters()[name]
        for html in variants:
            result = adapter.parse_search_page(html, adapter.build_search_url(country), country)
            assert [listing.source_listing_id for listing in result.listings] == ["m2478643671"]
            assert len(result.listings) == 1
            for listing in result.listings:
                assert listing.url.startswith(f"{adapter.site_url}/v/")
                assert listing.url != adapter.build_search_url(country)
                assert "/l/" not in listing.url


def test_viabovag_parses_cards_and_paginated_urls(fixture_html):
    adapter = build_adapters()["viabovag"]
    assert adapter.countries == ("NL",)
    assert adapter.availability == "active"
    assert adapter.build_search_url("NL") == "https://www.viabovag.nl/auto/occasion"
    assert adapter.build_search_url("NL", page=2) == "https://www.viabovag.nl/auto/occasion/pagina-2"

    result = adapter.parse_search_page(
        fixture_html("viabovag.html"),
        adapter.build_search_url("NL"),
        "NL",
    )
    assert result.has_next is True
    assert len(result.listings) == 2
    first = result.listings[0]
    assert first.source == "viabovag"
    assert first.source_listing_id == "4q2f0cm"
    assert first.brand == "Volkswagen"
    assert first.model == "Polo"
    assert first.version.startswith("1.0 TSI Life ACC")
    assert first.title.startswith("Volkswagen Polo 1.0 TSI Life ACC")
    assert first.year == 2021
    assert first.mileage_km == 73126
    assert first.price == 16950.0
    assert first.fuel == "Essence"
    assert first.gearbox == "Manuelle"
    assert first.power_hp == 95
    assert first.location == "oosterland"
    assert first.seller_type == "Dealer"
    assert first.images and first.images[0] == first.image_url
    assert "12 maanden BOVAG Garantie" in first.equipment
    assert isinstance(first.extra.get("raw"), dict)
    second = result.listings[1]
    assert second.source_listing_id == "dp17rc2"
    assert second.brand == "Isuzu"
    assert second.model == "D-Max"
    assert second.year == 2019
    assert second.mileage_km == 133375
    assert second.price == 22345.0
    assert second.fuel == "Diesel"
    assert second.gearbox == "Automatique"
    assert second.power_hp == 163


def test_autotrack_parses_json_ld_item_list_single_page(fixture_html):
    adapter = build_adapters()["autotrack"]
    assert adapter.countries == ("NL",)
    assert adapter.availability == "active"
    assert adapter.build_search_url("NL") == "https://www.autotrack.nl/aanbod"
    assert "robots.txt" in adapter.access_note

    result = adapter.parse_search_page(
        fixture_html("autotrack.html"),
        adapter.build_search_url("NL"),
        "NL",
    )
    # Deeper pages and query strings are disallowed by robots.txt.
    assert result.has_next is False
    assert len(result.listings) == 2
    first = result.listings[0]
    assert first.source == "autotrack"
    assert first.source_listing_id == "60598516"
    assert first.title == "Mitsubishi Outlander Hybride benzine [J-268-LL]"
    assert first.brand == "Mitsubishi"
    assert first.model == "Outlander"
    assert first.version == "Hybride benzine [J-268-LL]"
    assert first.year == 2020
    assert first.mileage_km == 122901
    assert first.price == 18999.0
    assert first.currency == "EUR"
    assert first.fuel == "Hybride"
    assert first.gearbox == "Automatique"
    assert first.power_hp == 135
    assert first.body_type == "SUV / Terreinwagen"
    assert first.location == "Waddinxveen"
    assert first.seller_name == "Groene Boom Auto's"
    assert first.seller_type == "AutoDealer"
    assert first.images and first.images[0].startswith("https://cdn.autotrack.nl/60598516/")
    assert isinstance(first.extra.get("raw"), dict)
    second = result.listings[1]
    assert second.source_listing_id == "60613284"
    assert second.brand == "Volvo"
    assert second.model == "V60"
    assert second.year == 2018
    assert second.mileage_km == 100813
    assert second.price == 18900.0
    assert second.fuel == "Essence"
    assert second.gearbox == "Manuelle"
    assert second.power_hp == 153
    assert second.body_type == "Stationwagen"
    assert second.location == "Terneuzen"


def test_robots_restricted_sources_are_marked_for_android_clients():
    adapters = build_adapters()
    assert adapters["autoscout24"].availability == "robots_restricted"
    assert adapters["mobilede"].availability == "robots_restricted"
    assert "robots.txt" in adapters["autoscout24"].access_note
    assert adapters["2dehands"].availability == "active"


def test_parsers_return_empty_on_garbage_or_challenge_pages(fixture_html):
    html = "<html><head><title>Just a moment...</title></head><body>blocked</body></html>"
    for adapter in build_adapters().values():
        result = adapter.parse_search_page(html, f"{adapter.site_url}/", adapter.default_country)
        assert result.listings == []
        assert result.has_next is False


def test_registry_aliases_resolve_common_source_names():
    adapters = build_adapters()
    assert resolve_adapter(adapters, "mobile.de").name == "mobilede"
    assert resolve_adapter(adapters, "2dehands.be").name == "2dehands"
    assert resolve_adapter(adapters, "AS24").name == "autoscout24"
    assert resolve_adapter(adapters, "viabovag.nl").name == "viabovag"
    assert resolve_adapter(adapters, "autotrack.nl").name == "autotrack"
    assert sorted(adapters) == [
        "2dehands",
        "2ememain",
        "autoscout24",
        "autotrack",
        "facebook_groups",
        "facebook_marketplace",
        "marktplaats",
        "mobilede",
        "viabovag",
        "vroom",
    ]
