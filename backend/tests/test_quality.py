import json
import random

import pytest

from app import cli
from app.core import quality
from app.core.quality import QualityAction, check
from app.models import Listing
from app.services.quality_audit import audit_listings
from app.services.scraper_service import ScrapeService
from app.storage.repository import Repository
from tests.helpers import QueueFetcher, StaticAdapter, make_settings, make_soft

YEAR = 2026


def _listing(source_listing_id="1", **overrides):
    data = dict(
        source="testportal",
        source_listing_id=source_listing_id,
        country="BE",
        url=f"https://example.test/listing/{source_listing_id}",
        title="Peugeot 208 2016 120000 km",
    )
    data.update(overrides)
    return Listing(**data)


def _group_post(title, description="", **overrides):
    return _listing(
        source="facebook_groups",
        title=title,
        description=description,
        extra={"provider": "apify", "network": "FACEBOOK_GROUPE"},
        **overrides,
    )


def test_funeral_post_is_rejected():
    post = _group_post(
        "Funérailles de notre cher papa",
        "Les funérailles auront lieu samedi. Merci pour vos prières et condoléances.",
    )
    verdict = check(post, YEAR)
    assert verdict.action == QualityAction.REJECT
    assert "funerailles" in verdict.reason
    # Same post on a regular portal is still not a vehicle.
    assert check(_listing(title="Funérailles de notre cher papa"), YEAR).action == QualityAction.REJECT


def test_wanted_ad_is_rejected():
    verdict = check(_group_post("Je cherche une Golf 7 diesel", "budget 8000"), YEAR)
    assert verdict.action == QualityAction.REJECT
    assert verdict.reason == "Demande d'achat, pas une annonce de vente"


def test_cheap_wheels_are_rejected():
    verdict = check(_listing(title="Jantes BMW 18 pouces", price=400.0), YEAR)
    assert verdict.action == QualityAction.REJECT
    assert verdict.reason.startswith("Pièce ou accessoire")


def test_real_car_is_kept():
    listing = _listing(title="Peugeot 208 2016 120000 km", brand="Peugeot", year=2016, mileage_km=120000, price=6500.0)
    assert check(listing, YEAR).action == QualityAction.KEEP


def test_mercedes_cdi_is_kept():
    listing = _listing(
        title="Mercedes C 220 CDI Avantgarde",
        description="Boîte auto, cuir, carnet complet. CDI 170 ch.",
        brand="Mercedes-Benz",
        year=2014,
        mileage_km=185000,
        price=11900.0,
    )
    assert check(listing, YEAR).action == QualityAction.KEEP


def test_camper_with_fridge_is_kept():
    listing = _group_post(
        "Camping-car Fiat Ducato Hymer",
        "Très bon état, frigo, chauffage, 4 couchages, 2011",
        year=2011,
        mileage_km=98000,
        price=32000.0,
    )
    assert check(listing, YEAR).action == QualityAction.KEEP


def test_monthly_lease_is_rejected():
    listing = _listing(
        title="Volkswagen Polo neuve", description="Seulement 199 €/mois tout compris", brand="Volkswagen", price=199.0
    )
    verdict = check(listing, YEAR)
    assert verdict.action == QualityAction.REJECT
    assert verdict.reason.startswith("Mensualité")


def test_impossible_year_is_cleared():
    listing = _listing(title="Peugeot 208", brand="Peugeot", year=2099, mileage_km=50000, price=9000.0)
    verdict = check(listing, YEAR)
    assert verdict.action != QualityAction.REJECT
    assert verdict.fixes == {"year": None}
    stored = {"title": "Peugeot 208", "year": 2016, "mileage_km": 9_999_999, "price": 9000.0}
    assert check(stored, YEAR).fixes == {"mileage_km": None}


def test_brands_work_without_catalogue(monkeypatch, tmp_path):
    monkeypatch.setattr(quality, "_catalogue_candidates", lambda: [tmp_path / "missing.json"])
    quality.brand_names.cache_clear()
    try:
        assert quality.find_brand("Superbe VW Golf") == "Volkswagen"
        assert quality.find_brand("Funérailles samedi") is None
    finally:
        quality.brand_names.cache_clear()


@pytest.mark.asyncio
async def test_scrape_never_saves_rejected_listings(tmp_path):
    adapter = StaticAdapter(
        [
            _listing("car", title="Peugeot 208 2016 120000 km", brand="Peugeot", year=2016, mileage_km=120000, price=6500.0),
            _listing("funeral", title="Funérailles de notre cher papa"),
        ]
    )
    settings = make_settings(tmp_path / "scrape.db", apify_token="")
    repository = Repository(settings.database_path)
    try:
        service = ScrapeService(
            settings, {adapter.name: adapter}, repository, QueueFetcher(["<html></html>"]), make_soft(settings)
        )
        summary = await service.scrape_source("testportal", "BE")
        assert summary.listings_created == 1
        assert summary.listings_rejected == 1
        assert repository.get_listing("testportal", "car") is not None
        assert repository.get_listing("testportal", "funeral") is None
    finally:
        repository.close()


class _FakeFirestore:
    enabled = True

    def __init__(self):
        self.synced = []

    async def sync_listings(self, listings):
        self.synced.extend(listings)
        return {"synced": len(self.synced), "failed": 0}


@pytest.mark.asyncio
async def test_audit_hides_rejected_listings_in_firestore(tmp_path):
    repository = Repository(str(tmp_path / "audit.db"))
    try:
        repository.upsert_listing(_listing("car", brand="Peugeot", year=2016, mileage_km=120000, price=6500.0))
        repository.upsert_listing(_group_post("Je cherche une Golf", source_listing_id="wanted"))
        firestore = _FakeFirestore()
        result = await audit_listings(repository, firestore_sync=firestore, rng=random.Random(1))
        assert result["checked"] == 2
        assert result["rejected"] == 1
        assert [item["source_listing_id"] for item in firestore.synced] == ["wanted"]
        assert firestore.synced[0]["is_active"] is False
        assert repository.get_listing("facebook_groups", "wanted")["is_active"] is False

        sampled = await audit_listings(repository, sample=1, rng=random.Random(1))
        assert sampled["checked"] == 1
    finally:
        repository.close()


def test_audit_cli_deactivates_rejected_listing(tmp_path, monkeypatch, capsys):
    db = tmp_path / "cli.db"
    repository = Repository(str(db))
    repository.upsert_listing(_listing("car", brand="Peugeot", year=2016, mileage_km=120000, price=6500.0))
    repository.upsert_listing(_group_post("Funérailles de notre cher papa", source_listing_id="funeral"))
    repository.close()

    settings = make_settings(db, apify_token="", firestore_sync_enabled=False)
    monkeypatch.setattr(cli, "get_settings", lambda: settings)
    cli.main(["audit"])
    summary = json.loads(capsys.readouterr().out)
    assert summary["checked"] == 2
    assert summary["rejected"] == 1
    assert list(summary["reasons"]) == ["Hors sujet (« funerailles »), pas un véhicule"]
    assert summary["firestore"]["enabled"] is False

    repository = Repository(str(db))
    try:
        assert repository.get_listing("facebook_groups", "funeral")["is_active"] is False
        assert repository.get_listing("testportal", "car")["is_active"] is True
    finally:
        repository.close()
