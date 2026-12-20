import sqlite3
from datetime import datetime, timezone

from app.models import Listing, ListingQuery, utcnow
from app.storage.repository import Repository


def _listing(**overrides):
    data = dict(
        source="2dehands",
        source_listing_id="a1",
        country="BE",
        url="https://www.2dehands.be/v/auto-s/ford/a1",
        title="Ford Focus 2019 90000 km",
        brand="Ford",
        model="Focus",
        year=2019,
        mileage_km=90000,
        price=15000.0,
        fuel="Essence",
        location="Aalst",
    )
    data.update(overrides)
    return Listing(**data)


def test_upsert_deduplicates_and_tracks_price_history(tmp_path):
    repo = Repository(str(tmp_path / "repo.db"))
    try:
        first = _listing()
        assert repo.upsert_listing(first) == ("created", False)
        assert repo.get_listing("2dehands", "a1")["price"] == 15000.0
        initial_history = repo.price_history("2dehands", "a1")
        assert len(initial_history) == 1
        assert initial_history[0]["price"] == 15000.0
        assert initial_history[0]["currency"] == "EUR"

        cheaper = first.model_copy(update={"price": 14500.0, "last_seen_at": utcnow()})
        assert repo.upsert_listing(cheaper) == ("updated", True)
        same_price = cheaper.model_copy(update={"last_seen_at": utcnow()})
        assert repo.upsert_listing(same_price) == ("updated", False)

        stored = repo.get_listing("2dehands", "a1")
        assert stored["price"] == 14500.0
        assert stored["is_active"] is True
        assert stored["first_seen_at"] <= stored["last_seen_at"]
        history = repo.price_history("2dehands", "a1")
        assert [point["price"] for point in history] == [15000.0, 14500.0]
        assert repo.get_listing("2dehands", "missing") is None
    finally:
        repo.close()


def test_listings_filters_pagination_and_stats(tmp_path):
    repo = Repository(str(tmp_path / "repo.db"))
    try:
        repo.upsert_listing(_listing())
        repo.upsert_listing(
            _listing(
                source="marktplaats",
                source_listing_id="m1",
                country="NL",
                url="https://www.marktplaats.nl/v/auto-s/audi/m1",
                title="Audi Q3 2021 50000 km",
                brand="Audi",
                model="Q3",
                year=2021,
                mileage_km=50000,
                price=22000.0,
                fuel="Diesel",
                location="Utrecht",
            )
        )

        def query(**kwargs):
            items, total = repo.list_listings(ListingQuery(**kwargs))
            return [item["source_listing_id"] for item in items], total

        assert query() == (["a1", "m1"], 2)
        assert query(query="ford") == (["a1"], 1)
        assert query(query="diesel") == (["m1"], 1)
        assert query(query="ford 2019") == (["a1"], 1)
        assert query(query="missing") == ([], 0)
        assert query(country="NL") == (["m1"], 1)
        assert query(sources=["marktplaats"]) == (["m1"], 1)
        assert query(max_price=20000) == (["a1"], 1)
        assert query(min_price=20000) == (["m1"], 1)
        assert query(min_year=2020) == (["m1"], 1)
        assert query(max_mileage_km=60000) == (["m1"], 1)

        page1, total = repo.list_listings(ListingQuery(page=1, page_size=1))
        page2, _ = repo.list_listings(ListingQuery(page=2, page_size=1))
        assert total == 2
        assert len(page1) == 1 and len(page2) == 1
        assert page1[0]["source_listing_id"] != page2[0]["source_listing_id"]

        stats = repo.stats()
        assert stats["listings_active"] == 2
        assert {row["source"]: row["listings"] for row in stats["listings_by_source"]} == {
            "2dehands": 1,
            "marktplaats": 1,
        }
        assert stats["price_history_points"] == 2
    finally:
        repo.close()


def test_scrape_runs_and_source_state_persistence(tmp_path):
    repo = Repository(str(tmp_path / "repo.db"))
    try:
        started = utcnow()
        run_id = repo.create_scrape_run("2dehands", "BE", "golf", started)
        repo.finish_scrape_run(
            run_id,
            status="blocked",
            pages_fetched=1,
            listings_seen=0,
            listings_created=0,
            listings_updated=0,
            price_changes=0,
            error="HTTP 403",
            finished_at=utcnow(),
        )
        runs = repo.list_scrape_runs(limit=10, source="2dehands")
        assert len(runs) == 1
        assert runs[0]["id"] == run_id
        assert runs[0]["status"] == "blocked"
        assert runs[0]["error"] == "HTTP 403"
        assert repo.list_scrape_runs(source="vroom") == []

        snapshot = {
            "consecutive_failures": 3,
            "paused_until": 1234.5,
            "slow_until": 1000.0,
            "interval_multiplier": 2.0,
            "last_error": "HTTP 403",
            "last_success_at": 500.0,
            "last_failure_at": 900.0,
        }
        repo.save_source_state("2dehands", snapshot)
        states = repo.list_source_states()
        assert len(states) == 1
        assert states[0]["source"] == "2dehands"
        assert states[0]["consecutive_failures"] == 3
        assert states[0]["paused_until"] == 1234.5
        assert states[0]["slow_until"] == 1000.0
        assert states[0]["last_error"] == "HTTP 403"
    finally:
        repo.close()


def test_deduplicates_by_canonical_url_and_title_price_km_year_hash(tmp_path):
    repo = Repository(str(tmp_path / "dedup.db"))
    try:
        first = _listing(url="https://www.2dehands.be/v/auto-s/ford/a1/?utm_source=news#top")
        assert repo.upsert_listing(first) == ("created", False)
        assert first.canonical_url == "https://2dehands.be/v/auto-s/ford/a1"
        assert first.dedup_hash

        # Different source/id/title, same canonical URL (http/www/tracking stripped) -> merged.
        duplicate_url = _listing(
            source="marktplaats",
            source_listing_id="m-url",
            country="NL",
            url="http://2dehands.be/v/auto-s/ford/a1?fbclid=abc",
            title="Ford Focus autre titre",
            price=14000.0,
            mileage_km=1,
            year=2001,
        )
        assert repo.upsert_listing(duplicate_url) == ("duplicate", False)
        stored = repo.get_listing("2dehands", "a1")
        alternatives = stored["extra"]["alternative_sources"]
        assert len(alternatives) == 1
        assert alternatives[0]["source"] == "marktplaats"
        assert alternatives[0]["sourceId"] == "m-url"
        assert repo.get_listing("marktplaats", "m-url") is None

        # Different URL/source, identical normalised title + price + mileage + year -> merged.
        duplicate_hash = _listing(
            source="2ememain",
            source_listing_id="e-1",
            url="https://www.2ememain.be/v/auto-s/ford/e-1",
            title="  ford   focus 2019 90000 km ",
            price=15000.0,
            mileage_km=90000,
            year=2019,
        )
        assert repo.upsert_listing(duplicate_hash) == ("duplicate", False)
        assert repo.get_listing("2ememain", "e-1") is None

        # Same title/km/year but a different price is a different listing.
        other_price = _listing(
            source="2ememain",
            source_listing_id="e-2",
            url="https://www.2ememain.be/v/auto-s/ford/e-2",
            price=14000.0,
        )
        assert repo.upsert_listing(other_price) == ("created", False)
        items, total = repo.list_listings(ListingQuery())
        assert total == 2
        assert len(repo.price_history("2dehands", "a1")) == 1
    finally:
        repo.close()


def test_fallback_search_url_never_merges_distinct_listings(tmp_path):
    repo = Repository(str(tmp_path / "fallback-url.db"))
    try:
        fallback_url = "https://www.2dehands.be/l/auto-s/"
        first = _listing(
            source_listing_id="a1",
            url=fallback_url,
            title="Ford Focus 2019 90000 km",
            price=15000.0,
        )
        second = _listing(
            source_listing_id="a2",
            url="https://2dehands.be/l/auto-s",
            title="Audi A3 2021 40000 km",
            brand="Audi",
            model="A3",
            year=2021,
            mileage_km=40000,
            price=22000.0,
        )
        assert first.canonical_url == second.canonical_url
        assert repo.upsert_listing(first) == ("created", False)
        assert repo.upsert_listing(second) == ("created", False)
        items, total = repo.list_listings(ListingQuery())
        assert total == 2
        assert {item["source_listing_id"] for item in items} == {"a1", "a2"}
        assert "alternative_sources" not in repo.get_listing("2dehands", "a1")["extra"]
    finally:
        repo.close()


def test_dedup_hash_needs_enough_signals_and_same_country(tmp_path):
    repo = Repository(str(tmp_path / "dedup-edge.db"))
    try:
        # Same title, no price/km/year: must not merge unrelated cars.
        first = _listing(
            source_listing_id="a1",
            url="https://www.2dehands.be/v/auto-s/peugeot/a1",
            title="Peugeot 208",
            brand="Peugeot",
            model="208",
            price=None,
            mileage_km=None,
            year=None,
        )
        assert repo.upsert_listing(first) == ("created", False)
        other = _listing(
            source="2ememain",
            source_listing_id="e1",
            url="https://www.2ememain.be/v/auto-s/peugeot/e1",
            title="Peugeot 208",
            brand="Peugeot",
            model="208",
            price=None,
            mileage_km=None,
            year=None,
        )
        assert repo.upsert_listing(other) == ("created", False)

        # Same title/price/km/year, different country: must not merge.
        be = _listing(
            source_listing_id="b1",
            url="https://www.2dehands.be/v/auto-s/opel/b1",
            title="Opel Corsa 2020 50000 km",
            brand="Opel",
            model="Corsa",
            year=2020,
            mileage_km=50000,
            price=10000.0,
            country="BE",
        )
        nl = _listing(
            source="marktplaats",
            source_listing_id="n1",
            country="NL",
            url="https://www.marktplaats.nl/v/auto-s/opel/n1",
            title="Opel Corsa 2020 50000 km",
            brand="Opel",
            model="Corsa",
            year=2020,
            mileage_km=50000,
            price=10000.0,
        )
        assert repo.upsert_listing(be) == ("created", False)
        assert repo.upsert_listing(nl) == ("created", False)
        _, total = repo.list_listings(ListingQuery())
        assert total == 4
    finally:
        repo.close()


def test_scrape_runs_filters_metrics_last_success_and_ping(tmp_path):
    repo = Repository(str(tmp_path / "metrics.db"))
    try:
        assert repo.ping() is True
        first_finished = datetime(2026, 1, 1, 12, 0, tzinfo=timezone.utc)
        second_finished = datetime(2026, 1, 1, 13, 0, tzinfo=timezone.utc)
        ok_run = repo.create_scrape_run("2dehands", "BE", "", utcnow())
        repo.finish_scrape_run(
            ok_run,
            status="ok",
            pages_fetched=1,
            listings_seen=2,
            listings_created=2,
            listings_updated=0,
            listings_duplicates=1,
            price_changes=0,
            error=None,
            finished_at=first_finished,
        )
        error_run = repo.create_scrape_run("2dehands", "BE", "", utcnow())
        repo.finish_scrape_run(
            error_run,
            status="error",
            pages_fetched=0,
            listings_seen=0,
            listings_created=0,
            listings_updated=0,
            price_changes=0,
            error="network down",
            finished_at=second_finished,
        )

        runs = repo.list_scrape_runs(limit=1, source="2dehands", offset=1)
        assert len(runs) == 1 and runs[0]["id"] == ok_run
        assert repo.count_scrape_runs(source="2dehands") == 2
        assert repo.count_scrape_runs(source="2dehands", status="ok") == 1
        assert repo.count_scrape_runs(source="vroom") == 0
        ok_runs = repo.list_scrape_runs(limit=10, source="2dehands", status="ok")
        assert [run["id"] for run in ok_runs] == [ok_run]
        assert ok_runs[0]["listings_duplicates"] == 1

        successes = repo.last_successful_scrapes()
        assert successes["2dehands"].startswith("2026-01-01T12:00:00")
        metrics = repo.scrape_metrics_by_source()["2dehands"]
        assert metrics["status"] == "error"
        assert metrics["last_success_at"].startswith("2026-01-01T12:00:00")
        assert repo.stats()["last_successful_scrapes"]["2dehands"].startswith("2026-01-01T12:00:00")
    finally:
        repo.close()


def test_legacy_v1_database_is_migrated_with_new_columns_and_backfill(tmp_path):
    db_path = tmp_path / "legacy.db"
    conn = sqlite3.connect(db_path)
    conn.executescript(
        """
        CREATE TABLE listings (
            source TEXT NOT NULL, source_listing_id TEXT NOT NULL, country TEXT NOT NULL,
            url TEXT NOT NULL, title TEXT NOT NULL, brand TEXT NOT NULL DEFAULT '',
            model TEXT NOT NULL DEFAULT '', year INTEGER, mileage_km INTEGER, price REAL,
            currency TEXT NOT NULL DEFAULT 'EUR', fuel TEXT NOT NULL DEFAULT '',
            gearbox TEXT NOT NULL DEFAULT '', body_type TEXT NOT NULL DEFAULT '',
            location TEXT NOT NULL DEFAULT '', seller_type TEXT NOT NULL DEFAULT '',
            seller_name TEXT NOT NULL DEFAULT '', seller_phone TEXT NOT NULL DEFAULT '',
            image_url TEXT NOT NULL DEFAULT '', description TEXT NOT NULL DEFAULT '',
            published_label TEXT NOT NULL DEFAULT '', fingerprint TEXT NOT NULL DEFAULT '',
            first_seen_at TEXT NOT NULL, last_seen_at TEXT NOT NULL,
            is_active INTEGER NOT NULL DEFAULT 1, PRIMARY KEY (source, source_listing_id)
        );
        CREATE TABLE scrape_runs (
            id INTEGER PRIMARY KEY AUTOINCREMENT, source TEXT NOT NULL,
            country TEXT NOT NULL DEFAULT '', query TEXT NOT NULL DEFAULT '', status TEXT NOT NULL,
            pages_fetched INTEGER NOT NULL DEFAULT 0, listings_seen INTEGER NOT NULL DEFAULT 0,
            listings_created INTEGER NOT NULL DEFAULT 0, listings_updated INTEGER NOT NULL DEFAULT 0,
            price_changes INTEGER NOT NULL DEFAULT 0, error TEXT,
            started_at TEXT NOT NULL, finished_at TEXT
        );
        INSERT INTO listings (
            source, source_listing_id, country, url, title, brand, model, year, mileage_km,
            price, image_url, first_seen_at, last_seen_at
        ) VALUES (
            '2dehands', 'old1', 'BE', 'https://www.2dehands.be/v/auto-s/ford/old1/?utm_source=x',
            'Ford Focus 2019 90000 km', 'Ford', 'Focus', 2019, 90000, 15000,
            'https://img.example/old1.jpg', '2026-01-01T00:00:00+00:00', '2026-01-01T00:00:00+00:00'
        );
        """
    )
    conn.commit()
    conn.close()

    repo = Repository(str(db_path))
    try:
        item = repo.get_listing("2dehands", "old1")
        assert item is not None
        assert item["version"] == ""
        assert item["power_hp"] is None
        assert item["images"] == ["https://img.example/old1.jpg"]
        assert item["equipment"] == []
        assert item["extra"] == {}
        assert item["canonical_url"] == "https://2dehands.be/v/auto-s/ford/old1"
        assert item["dedup_hash"]
        runs = repo.list_scrape_runs()
        assert runs == []
        run_id = repo.create_scrape_run("2dehands", "BE", "", utcnow())
        repo.finish_scrape_run(
            run_id,
            status="ok",
            pages_fetched=1,
            listings_seen=1,
            listings_created=1,
            listings_updated=0,
            listings_duplicates=1,
            price_changes=0,
            error=None,
            finished_at=utcnow(),
        )
        assert repo.list_scrape_runs()[0]["listings_duplicates"] == 1
    finally:
        repo.close()


def test_deactivate_stale_listings_returns_only_unseen_rows(tmp_path):
    repo = Repository(str(tmp_path / "repo.db"))
    old = datetime(2026, 1, 1, tzinfo=timezone.utc)
    try:
        repo.upsert_listing(_listing(last_seen_at=old))
        repo.upsert_listing(
            _listing(
                source_listing_id="a2",
                url="https://www.2dehands.be/v/auto-s/peugeot/a2",
                title="Peugeot 208 2020 60000 km",
                brand="Peugeot",
                model="208",
                year=2020,
                mileage_km=60000,
                price=12000.0,
                last_seen_at=old,
            )
        )
        repo.upsert_listing(
            _listing(
                source="marktplaats",
                source_listing_id="m1",
                country="NL",
                url="https://www.marktplaats.nl/v/auto-s/audi/m1",
                title="Audi Q3 2021 50000 km",
                brand="Audi",
                model="Q3",
                year=2021,
                mileage_km=50000,
                price=22000.0,
                last_seen_at=old,
            )
        )
        cutoff = datetime(2026, 6, 1, tzinfo=timezone.utc)
        stale = repo.deactivate_stale_listings("2dehands", "BE", seen_before=cutoff, keep_ids={"a2"})
        assert [item["source_listing_id"] for item in stale] == ["a1"]
        assert stale[0]["is_active"] is False
        assert repo.get_listing("2dehands", "a1")["is_active"] is False
        assert repo.get_listing("2dehands", "a2")["is_active"] is True
        assert repo.get_listing("marktplaats", "m1")["is_active"] is True
        items, total = repo.list_listings(ListingQuery())
        assert total == 2
        assert "a1" not in {item["source_listing_id"] for item in items}
        # Rows already inactive are not returned a second time.
        assert repo.deactivate_stale_listings("2dehands", "BE", seen_before=cutoff, keep_ids={"a2"}) == []
    finally:
        repo.close()
