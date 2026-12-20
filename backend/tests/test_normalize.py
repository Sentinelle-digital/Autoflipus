from app.core.normalize import (
    absolute_url,
    canonical_fuel,
    canonical_gearbox,
    canonical_seller_type,
    canonical_url,
    clean_text,
    content_fingerprint,
    dedup_hash,
    derive_version,
    extract_trailing_id,
    is_search_page_url,
    matches_query,
    parse_equipment,
    parse_mileage_km,
    parse_power_hp,
    parse_price,
    parse_year,
)


def test_parse_price_handles_european_formats_and_no_price():
    assert parse_price("€ 4 190") == 4190.0
    assert parse_price("19\u202f950 €") == 19950.0
    assert parse_price("18.500 €") == 18500.0
    assert parse_price("1.234,56 €") == 1234.56
    assert parse_price("1,234.56 EUR") == 1234.56
    assert parse_price("12 500,--)") == 12500.0
    assert parse_price("Prix sur demande") is None
    assert parse_price("Preis auf Anfrage") is None
    assert parse_price("") is None
    assert parse_price(None) is None


def test_parse_mileage_and_year_are_bounded():
    assert parse_mileage_km("86 070 km") == 86070
    assert parse_mileage_km("33.949 km") == 33949
    assert parse_mileage_km(131000) == 131000
    assert parse_mileage_km("inconnu") is None
    assert parse_mileage_km("9 999 999 km") is None

    assert parse_year("01-2016") == 2016
    assert parse_year("2020-05-01") == 2020
    assert parse_year("2019") == 2019
    assert parse_year("Numéro 1234") is None
    assert parse_year(None) is None


def test_fuel_and_gearbox_are_canonicalised():
    assert canonical_fuel("Benzine") == "Essence"
    assert canonical_fuel("Diesel") == "Diesel"
    assert canonical_fuel("Hybride rechargeable") == "Hybride"
    assert canonical_fuel("Elektro") == "Électrique"
    assert canonical_fuel("LPG") == "GPL"
    assert canonical_gearbox("Handgeschakeld") == "Manuelle"
    assert canonical_gearbox("Boîte automatique") == "Automatique"
    assert canonical_gearbox("DSG") == "Automatique"


def test_urls_text_and_fingerprint_helpers():
    assert clean_text("  Audi\u00a0Q2\n 2020 ") == "Audi Q2 2020"
    assert absolute_url("https://www.vroom.be", "//img.example/a.jpg") == "https://img.example/a.jpg"
    assert absolute_url("https://www.vroom.be/fr/offres/", "audi-q2-1") == "https://www.vroom.be/fr/offres/audi-q2-1"
    assert extract_trailing_id("/fr/voitures-occasion/audi-q2-317839526") == "317839526"

    same = content_fingerprint(brand="Audi", model="Q2", year=2020, mileage_km=33949, title="Audi Q2")
    other_price = content_fingerprint(brand="audi", model=" q2 ", year=2020, mileage_km=33949, title="Audi Q2")
    assert same == other_price
    assert same != content_fingerprint(brand="Audi", model="Q3", year=2020, mileage_km=33949, title="Audi Q3")

    fields = {"title": "Audi Q2 30 TFSI", "fuel": "Essence", "description": "Garantie 12 mois"}
    assert matches_query(fields, "audi essence")
    assert matches_query(fields, "")
    assert not matches_query(fields, "diesel")


def test_canonical_url_and_dedup_hash():
    assert canonical_url("") == ""
    assert (
        canonical_url("HTTP://WWW.2dehands.be/v/auto-s/ford/a1/?utm_source=x&b=2&a=1#frag")
        == "https://2dehands.be/v/auto-s/ford/a1?a=1&b=2"
    )
    assert canonical_url("https://www.2dehands.be/v/auto-s/ford/a1") == canonical_url(
        "https://2dehands.be/v/auto-s/ford/a1/"
    )
    left = dedup_hash(title="Ford Focus 2019 90000 km", price=15000, mileage_km=90000, year=2019)
    right = dedup_hash(title="  ford   focus 2019 90000 km ", price=15000.0, mileage_km=90000, year=2019)
    assert left == right
    assert left != dedup_hash(title="Ford Focus 2019 90000 km", price=14500.0, mileage_km=90000, year=2019)
    assert left != dedup_hash(title="Ford Focus 2019 90000 km", price=15000.0, mileage_km=91000, year=2019)


def test_search_page_urls_are_detected_but_detail_urls_are_not():
    assert is_search_page_url("https://www.2dehands.be/l/auto-s/")
    assert is_search_page_url("https://www.2dehands.be/l/auto-s/p/2/")
    assert is_search_page_url("https://www.2ememain.be/l/autos/")
    assert is_search_page_url("https://www.vroom.be/fr/offres/voitures-occasion?page=2")
    assert is_search_page_url("https://www.autoscout24.be/fr/lst?atype=C")
    assert is_search_page_url("https://suchen.mobile.de/fahrzeuge/search.html?pageNumber=1")
    assert is_search_page_url("https://www.viabovag.nl/auto/occasion")
    assert is_search_page_url("https://www.viabovag.nl/auto/occasion/pagina-2")
    assert is_search_page_url("https://www.autotrack.nl/aanbod")
    assert not is_search_page_url("https://www.2dehands.be/v/auto-s/ford/a1")
    assert not is_search_page_url("https://www.viabovag.nl/auto/aanbod/volkswagen-polo-4q2f0cm")
    assert not is_search_page_url("https://www.autotrack.nl/a/mitsubishi-outlander-2020-60598516")
    assert not is_search_page_url("")


def test_android_mapping_helpers():
    assert parse_power_hp("60 kW (82 Ch)") == 82
    assert parse_power_hp("150") == 150
    assert parse_power_hp("n/a") is None
    assert canonical_seller_type("Dealer") == "DEALER"
    assert canonical_seller_type("PrivateSeller") == "PRIVATE"
    assert canonical_seller_type("particulier") == "PRIVATE"
    assert canonical_seller_type("Professionnel") == "DEALER"
    assert canonical_seller_type("") == "UNKNOWN"
    assert derive_version("Citroën C3 1.2 PureTech Exclusive", "Citroën", "C3") == "1.2 PureTech Exclusive"
    assert derive_version("Audi Q2", "Audi", "Q2") == ""
    assert derive_version("Ford Focus Clipper", "Ford", "Focus") == "Clipper"
    assert derive_version("Audi Q2", "Audi", "Q2", explicit="30 TFSI") == "30 TFSI"
    assert parse_equipment("Garantie, navigation, Garantie") == ["Garantie", "navigation"]
    assert parse_equipment(["Bluetooth", " bluetooth ", ""]) == ["Bluetooth"]
