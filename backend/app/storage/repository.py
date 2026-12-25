from __future__ import annotations

import json
import os
import sqlite3
import threading
from datetime import datetime, timezone
from typing import Any

from ..core.normalize import canonical_url, clean_text, dedup_hash, is_search_page_url
from ..models import Listing, ListingQuery, utcnow


def _iso(value: datetime) -> str:
    if value.tzinfo is None:
        value = value.replace(tzinfo=timezone.utc)
    return value.astimezone(timezone.utc).isoformat(timespec="seconds")


LISTING_COLUMNS = (
    "source",
    "source_listing_id",
    "country",
    "url",
    "title",
    "brand",
    "model",
    "version",
    "year",
    "mileage_km",
    "price",
    "currency",
    "fuel",
    "power_hp",
    "gearbox",
    "body_type",
    "doors",
    "seats",
    "equipment",
    "location",
    "seller_type",
    "seller_name",
    "seller_phone",
    "image_url",
    "images",
    "description",
    "published_label",
    "extra",
    "fingerprint",
    "canonical_url",
    "dedup_hash",
    "first_seen_at",
    "last_seen_at",
    "is_active",
)

_JSON_LISTING_COLUMNS: dict[str, Any] = {
    "equipment": list,
    "images": list,
    "extra": dict,
}

_LISTING_MIGRATIONS: dict[str, str] = {
    "version": "TEXT NOT NULL DEFAULT ''",
    "power_hp": "INTEGER",
    "doors": "INTEGER",
    "seats": "INTEGER",
    "equipment": "TEXT NOT NULL DEFAULT '[]'",
    "images": "TEXT NOT NULL DEFAULT '[]'",
    "extra": "TEXT NOT NULL DEFAULT '{}'",
    "canonical_url": "TEXT NOT NULL DEFAULT ''",
    "dedup_hash": "TEXT NOT NULL DEFAULT ''",
}

_SCHEMA = """
CREATE TABLE IF NOT EXISTS listings (
    source TEXT NOT NULL,
    source_listing_id TEXT NOT NULL,
    country TEXT NOT NULL,
    url TEXT NOT NULL,
    title TEXT NOT NULL,
    brand TEXT NOT NULL DEFAULT '',
    model TEXT NOT NULL DEFAULT '',
    version TEXT NOT NULL DEFAULT '',
    year INTEGER,
    mileage_km INTEGER,
    price REAL,
    currency TEXT NOT NULL DEFAULT 'EUR',
    fuel TEXT NOT NULL DEFAULT '',
    power_hp INTEGER,
    gearbox TEXT NOT NULL DEFAULT '',
    body_type TEXT NOT NULL DEFAULT '',
    doors INTEGER,
    seats INTEGER,
    equipment TEXT NOT NULL DEFAULT '[]',
    location TEXT NOT NULL DEFAULT '',
    seller_type TEXT NOT NULL DEFAULT '',
    seller_name TEXT NOT NULL DEFAULT '',
    seller_phone TEXT NOT NULL DEFAULT '',
    image_url TEXT NOT NULL DEFAULT '',
    images TEXT NOT NULL DEFAULT '[]',
    description TEXT NOT NULL DEFAULT '',
    published_label TEXT NOT NULL DEFAULT '',
    extra TEXT NOT NULL DEFAULT '{}',
    fingerprint TEXT NOT NULL DEFAULT '',
    canonical_url TEXT NOT NULL DEFAULT '',
    dedup_hash TEXT NOT NULL DEFAULT '',
    first_seen_at TEXT NOT NULL,
    last_seen_at TEXT NOT NULL,
    is_active INTEGER NOT NULL DEFAULT 1,
    PRIMARY KEY (source, source_listing_id)
);

CREATE TABLE IF NOT EXISTS price_history (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    source TEXT NOT NULL,
    source_listing_id TEXT NOT NULL,
    price REAL,
    currency TEXT NOT NULL DEFAULT 'EUR',
    observed_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_price_history_listing
    ON price_history(source, source_listing_id, observed_at);

CREATE TABLE IF NOT EXISTS scrape_runs (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    source TEXT NOT NULL,
    country TEXT NOT NULL DEFAULT '',
    query TEXT NOT NULL DEFAULT '',
    status TEXT NOT NULL,
    pages_fetched INTEGER NOT NULL DEFAULT 0,
    listings_seen INTEGER NOT NULL DEFAULT 0,
    listings_created INTEGER NOT NULL DEFAULT 0,
    listings_updated INTEGER NOT NULL DEFAULT 0,
    listings_duplicates INTEGER NOT NULL DEFAULT 0,
    price_changes INTEGER NOT NULL DEFAULT 0,
    error TEXT,
    started_at TEXT NOT NULL,
    finished_at TEXT
);
CREATE INDEX IF NOT EXISTS idx_scrape_runs_started ON scrape_runs(started_at);

CREATE TABLE IF NOT EXISTS source_state (
    source TEXT PRIMARY KEY,
    consecutive_failures INTEGER NOT NULL DEFAULT 0,
    paused_until REAL NOT NULL DEFAULT 0,
    slow_until REAL NOT NULL DEFAULT 0,
    interval_multiplier REAL NOT NULL DEFAULT 1.0,
    last_error TEXT NOT NULL DEFAULT '',
    last_success_at REAL,
    last_failure_at REAL
);

CREATE TABLE IF NOT EXISTS rate_limit_state (
    source TEXT PRIMARY KEY,
    next_allowed_at REAL NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS alert_rules (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id TEXT NOT NULL DEFAULT '',
    name TEXT NOT NULL,
    query TEXT NOT NULL DEFAULT '',
    sources TEXT NOT NULL DEFAULT '[]',
    countries TEXT NOT NULL DEFAULT '[]',
    brand TEXT NOT NULL DEFAULT '',
    model TEXT NOT NULL DEFAULT '',
    fuel TEXT NOT NULL DEFAULT '',
    gearbox TEXT NOT NULL DEFAULT '',
    body_type TEXT NOT NULL DEFAULT '',
    min_price REAL,
    max_price REAL,
    min_year INTEGER,
    max_year INTEGER,
    min_mileage_km INTEGER,
    max_mileage_km INTEGER,
    webhook_url TEXT NOT NULL DEFAULT '',
    fcm_token TEXT NOT NULL DEFAULT '',
    enabled INTEGER NOT NULL DEFAULT 1,
    language TEXT NOT NULL DEFAULT 'fr',
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL,
    last_triggered_at TEXT
);
CREATE INDEX IF NOT EXISTS idx_alert_rules_enabled ON alert_rules(enabled);

CREATE TABLE IF NOT EXISTS alert_events (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    alert_id INTEGER NOT NULL REFERENCES alert_rules(id) ON DELETE CASCADE,
    channel TEXT NOT NULL,
    source TEXT NOT NULL,
    source_listing_id TEXT NOT NULL,
    title TEXT NOT NULL DEFAULT '',
    listing_url TEXT NOT NULL DEFAULT '',
    price REAL,
    currency TEXT NOT NULL DEFAULT 'EUR',
    status TEXT NOT NULL DEFAULT 'pending',
    error TEXT NOT NULL DEFAULT '',
    created_at TEXT NOT NULL,
    delivered_at TEXT,
    UNIQUE(alert_id, channel, source, source_listing_id)
);
CREATE INDEX IF NOT EXISTS idx_alert_events_alert ON alert_events(alert_id, id);
CREATE INDEX IF NOT EXISTS idx_alert_events_status ON alert_events(status);
"""

_ALERT_COLUMNS = (
    "user_id",
    "name",
    "query",
    "sources",
    "countries",
    "brand",
    "model",
    "fuel",
    "gearbox",
    "body_type",
    "min_price",
    "max_price",
    "min_year",
    "max_year",
    "min_mileage_km",
    "max_mileage_km",
    "webhook_url",
    "fcm_token",
    "enabled",
    "language",
)
_ALERT_JSON_COLUMNS = {"sources": list, "countries": list}


def _load_json(raw: Any, expected: type, default: Any) -> Any:
    if isinstance(raw, expected):
        return raw
    if not isinstance(raw, str) or not raw:
        return default
    try:
        parsed = json.loads(raw)
    except (TypeError, ValueError):
        return default
    return parsed if isinstance(parsed, expected) else default


def _dump_json(value: Any, fallback: Any) -> str:
    if not isinstance(value, type(fallback)):
        value = fallback
    return json.dumps(value, ensure_ascii=False, separators=(",", ":"))


_LISTING_ORDER_BY = {
    "recent": "last_seen_at DESC, source ASC, source_listing_id ASC",
    "price_asc": "CASE WHEN price IS NULL THEN 1 ELSE 0 END, price ASC, last_seen_at DESC, source ASC, source_listing_id ASC",
    "price_desc": "CASE WHEN price IS NULL THEN 1 ELSE 0 END, price DESC, last_seen_at DESC, source ASC, source_listing_id ASC",
    "mileage_asc": "CASE WHEN mileage_km IS NULL THEN 1 ELSE 0 END, mileage_km ASC, last_seen_at DESC, source ASC, source_listing_id ASC",
    "mileage_desc": "CASE WHEN mileage_km IS NULL THEN 1 ELSE 0 END, mileage_km DESC, last_seen_at DESC, source ASC, source_listing_id ASC",
    "year_asc": "CASE WHEN year IS NULL THEN 1 ELSE 0 END, year ASC, last_seen_at DESC, source ASC, source_listing_id ASC",
    "year_desc": "CASE WHEN year IS NULL THEN 1 ELSE 0 END, year DESC, last_seen_at DESC, source ASC, source_listing_id ASC",
}


class Repository:
    """SQLite persistence for listings, price history, scrape runs, soft mode and rate limits."""

    def __init__(self, database_path: str):
        self.database_path = database_path
        if database_path != ":memory:":
            parent = os.path.dirname(os.path.abspath(database_path))
            os.makedirs(parent, exist_ok=True)
        self._conn = sqlite3.connect(database_path, check_same_thread=False)
        self._conn.row_factory = sqlite3.Row
        self._lock = threading.RLock()
        with self._lock:
            if database_path != ":memory:":
                self._conn.execute("PRAGMA journal_mode=WAL")
            self._conn.execute("PRAGMA foreign_keys=ON")
            self._conn.executescript(_SCHEMA)
            self._migrate()
            self._conn.commit()

    def _table_columns(self, table: str) -> set[str]:
        return {row["name"] for row in self._conn.execute(f"PRAGMA table_info({table})").fetchall()}

    def _migrate(self) -> None:
        """Bring v1 SQLite databases up to the current schema without losing rows."""
        existing = self._table_columns("listings")
        for column, ddl in _LISTING_MIGRATIONS.items():
            if column not in existing:
                self._conn.execute(f"ALTER TABLE listings ADD COLUMN {column} {ddl}")
        run_columns = self._table_columns("scrape_runs")
        if "listings_duplicates" not in run_columns:
            self._conn.execute(
                "ALTER TABLE scrape_runs ADD COLUMN listings_duplicates INTEGER NOT NULL DEFAULT 0"
            )
        alert_columns = self._table_columns("alert_rules")
        if "user_id" not in alert_columns:
            self._conn.execute(
                "ALTER TABLE alert_rules ADD COLUMN user_id TEXT NOT NULL DEFAULT ''"
            )
        if "language" not in alert_columns:
            self._conn.execute("ALTER TABLE alert_rules ADD COLUMN language TEXT NOT NULL DEFAULT 'fr'")

        for index_sql in (
            "CREATE INDEX IF NOT EXISTS idx_listings_country ON listings(country)",
            "CREATE INDEX IF NOT EXISTS idx_listings_last_seen ON listings(last_seen_at)",
            "CREATE INDEX IF NOT EXISTS idx_listings_fingerprint ON listings(fingerprint)",
            "CREATE INDEX IF NOT EXISTS idx_listings_price ON listings(price)",
            "CREATE INDEX IF NOT EXISTS idx_listings_year ON listings(year)",
            "CREATE INDEX IF NOT EXISTS idx_listings_mileage ON listings(mileage_km)",
        ):
            self._conn.execute(index_sql)

        # Backfill canonical URL / hash / images for rows created before this schema version.
        rows = self._conn.execute(
            "SELECT source, source_listing_id, url, title, price, mileage_km, year, image_url, "
            "canonical_url, dedup_hash, images FROM listings "
            "WHERE canonical_url = '' OR dedup_hash = '' OR (images = '[]' AND image_url != '')"
        ).fetchall()
        for row in rows:
            canon = row["canonical_url"] or canonical_url(row["url"])
            digest = row["dedup_hash"] or dedup_hash(
                title=row["title"],
                price=row["price"],
                mileage_km=row["mileage_km"],
                year=row["year"],
            )
            images_raw = row["images"]
            images = _load_json(images_raw, list, [])
            if not images and row["image_url"]:
                images = [row["image_url"]]
            self._conn.execute(
                "UPDATE listings SET canonical_url = ?, dedup_hash = ?, images = ? "
                "WHERE source = ? AND source_listing_id = ?",
                (canon, digest, _dump_json(images, []), row["source"], row["source_listing_id"]),
            )
        self._conn.execute(
            "CREATE INDEX IF NOT EXISTS idx_listings_canonical_url ON listings(canonical_url)"
        )
        self._conn.execute(
            "CREATE INDEX IF NOT EXISTS idx_listings_dedup_hash ON listings(dedup_hash)"
        )

    def close(self) -> None:
        with self._lock:
            self._conn.close()

    def ping(self) -> bool:
        """Lightweight database health check used by /health."""
        with self._lock:
            try:
                return self._conn.execute("SELECT 1").fetchone()[0] == 1
            except sqlite3.Error:
                return False

    # ---------------------------------------------------------------- listings
    def _listing_data(self, listing: Listing) -> dict[str, Any]:
        data: dict[str, Any] = {}
        for column in LISTING_COLUMNS:
            value = getattr(listing, column)
            if column in _JSON_LISTING_COLUMNS:
                value = _dump_json(value, _JSON_LISTING_COLUMNS[column]())
            data[column] = value
        for key in ("first_seen_at", "last_seen_at"):
            data[key] = _iso(data[key])
        data["is_active"] = 1 if listing.is_active else 0
        data["price"] = float(listing.price) if listing.price is not None else None
        data["source"] = str(data["source"]).strip()
        data["source_listing_id"] = str(data["source_listing_id"]).strip()
        data["canonical_url"] = (data["canonical_url"] or "").strip()
        data["dedup_hash"] = (data["dedup_hash"] or "").strip()
        return data

    def upsert_listing(self, listing: Listing) -> tuple[str, bool]:
        """Insert or refresh a listing.

        Returns (created|updated|duplicate, price_changed). A listing that matches an existing
        row through its canonical URL or title/price/mileage/year hash is merged into that row
        (provenance goes to extra.alternative_sources) instead of creating a duplicate.
        """
        data = self._listing_data(listing)

        with self._lock:
            existing = self._conn.execute(
                "SELECT price, currency FROM listings WHERE source = ? AND source_listing_id = ?",
                (data["source"], data["source_listing_id"]),
            ).fetchone()
            if existing is not None:
                return self._update_existing(data, existing)

            duplicate = self._find_duplicate(data)
            if duplicate is not None:
                self._merge_duplicate(duplicate, data)
                self._conn.commit()
                return "duplicate", False

            columns = ", ".join(LISTING_COLUMNS)
            placeholders = ", ".join("?" for _ in LISTING_COLUMNS)
            self._conn.execute(
                f"INSERT INTO listings ({columns}) VALUES ({placeholders})",
                tuple(data[column] for column in LISTING_COLUMNS),
            )
            self._insert_price_history(data)
            self._conn.commit()
            return "created", False

    def _update_existing(self, data: dict[str, Any], existing: sqlite3.Row) -> tuple[str, bool]:
        price_changed = existing["price"] != data["price"]
        update_columns = [
            column
            for column in LISTING_COLUMNS
            if column not in ("source", "source_listing_id", "first_seen_at")
        ]
        assignments = ", ".join(f"{column} = ?" for column in update_columns)
        self._conn.execute(
            f"UPDATE listings SET {assignments} WHERE source = ? AND source_listing_id = ?",
            tuple(data[column] for column in update_columns)
            + (data["source"], data["source_listing_id"]),
        )
        if price_changed:
            self._insert_price_history(data)
        self._conn.commit()
        return "updated", price_changed

    def deactivate_stale_listings(
        self,
        source: str,
        country: str,
        *,
        seen_before: datetime,
        keep_ids: set[str] | None = None,
    ) -> list[dict[str, Any]]:
        """Deactivate active listings of a source/country that a full scrape did not see.

        Only listings last seen strictly before ``seen_before`` are touched, and ids in
        ``keep_ids`` are never deactivated. Returns the deactivated rows so callers can
        mirror the new state (for example to Firestore).
        """
        keep = set(keep_ids or ())
        with self._lock:
            rows = self._conn.execute(
                "SELECT * FROM listings WHERE source = ? AND country = ? AND is_active = 1 "
                "AND last_seen_at < ?",
                (source, country, _iso(seen_before)),
            ).fetchall()
            stale = [row for row in rows if row["source_listing_id"] not in keep]
            if not stale:
                return []
            self._conn.executemany(
                "UPDATE listings SET is_active = 0 WHERE source = ? AND source_listing_id = ?",
                [(row["source"], row["source_listing_id"]) for row in stale],
            )
            self._conn.commit()
        items = [self._row_to_listing(row) for row in stale]
        for item in items:
            item["is_active"] = False
        return items

    def list_active_listings(self) -> list[dict[str, Any]]:
        """Every active listing (used by the quality audit)."""
        with self._lock:
            rows = self._conn.execute(
                "SELECT * FROM listings WHERE is_active = 1 ORDER BY source ASC, source_listing_id ASC"
            ).fetchall()
        return [self._row_to_listing(row) for row in rows]

    def deactivate_listings(self, keys: list[tuple[str, str]]) -> int:
        """Mark the given (source, source_listing_id) listings inactive; returns rows changed."""
        if not keys:
            return 0
        with self._lock:
            before = self._conn.total_changes
            self._conn.executemany(
                "UPDATE listings SET is_active = 0 WHERE source = ? AND source_listing_id = ? AND is_active = 1",
                keys,
            )
            self._conn.commit()
            return self._conn.total_changes - before

    def _find_duplicate(self, data: dict[str, Any]) -> sqlite3.Row | None:
        clauses: list[str] = []
        params: list[Any] = []
        # Search/index pages (fallback URLs) are shared by every listing on the page.
        # They must never be used to merge listings.
        usable_url = bool(data["canonical_url"]) and not is_search_page_url(data["canonical_url"])
        if usable_url:
            clauses.append("canonical_url = ?")
            params.append(data["canonical_url"])
        # A title-only hash (missing price/km/year) would merge unrelated cars; require at
        # least two of the three numeric signals and keep the comparison inside one country.
        numeric_signals = sum(
            data.get(field) is not None for field in ("price", "mileage_km", "year")
        )
        if data["dedup_hash"] and numeric_signals >= 2:
            clauses.append("(dedup_hash = ? AND country = ?)")
            params.extend([data["dedup_hash"], data["country"]])
        if not clauses:
            return None
        order_params = [data["canonical_url"]] if usable_url else [""]
        return self._conn.execute(
            "SELECT source, source_listing_id, images, extra, canonical_url, dedup_hash "
            f"FROM listings WHERE ({' OR '.join(clauses)}) "
            "ORDER BY CASE WHEN canonical_url = ? THEN 0 ELSE 1 END, last_seen_at DESC LIMIT 1",
            params + order_params,
        ).fetchone()

    def _merge_duplicate(self, duplicate: sqlite3.Row, data: dict[str, Any]) -> None:
        existing_images = _load_json(duplicate["images"], list, [])
        incoming_images = _load_json(data["images"], list, [])
        merged_images: list[str] = []
        seen_images: set[str] = set()
        for image in [*existing_images, *incoming_images]:
            if not isinstance(image, str) or not image.strip():
                continue
            key = image.strip().lower()
            if key in seen_images:
                continue
            seen_images.add(key)
            merged_images.append(image.strip())

        extra = _load_json(duplicate["extra"], dict, {})
        alternatives = extra.get("alternative_sources")
        if not isinstance(alternatives, list):
            alternatives = []
        alternative = {
            "source": data["source"],
            "sourceId": data["source_listing_id"],
            "country": data["country"],
            "url": data["url"],
            "price": data["price"],
            "currency": data["currency"],
            "seenAt": data["last_seen_at"],
        }
        if not any(
            isinstance(entry, dict)
            and entry.get("source") == alternative["source"]
            and entry.get("sourceId") == alternative["sourceId"]
            for entry in alternatives
        ):
            alternatives.append(alternative)
        extra["alternative_sources"] = alternatives

        self._conn.execute(
            "UPDATE listings SET last_seen_at = ?, is_active = 1, images = ?, extra = ?, "
            "canonical_url = CASE WHEN canonical_url = '' THEN ? ELSE canonical_url END, "
            "dedup_hash = CASE WHEN dedup_hash = '' THEN ? ELSE dedup_hash END "
            "WHERE source = ? AND source_listing_id = ?",
            (
                data["last_seen_at"],
                _dump_json(merged_images, []),
                _dump_json(extra, {}),
                data["canonical_url"],
                data["dedup_hash"],
                duplicate["source"],
                duplicate["source_listing_id"],
            ),
        )

    def _insert_price_history(self, data: dict[str, Any]) -> None:
        self._conn.execute(
            "INSERT INTO price_history (source, source_listing_id, price, currency, observed_at) "
            "VALUES (?, ?, ?, ?, ?)",
            (
                data["source"],
                data["source_listing_id"],
                data["price"],
                data["currency"],
                data["last_seen_at"],
            ),
        )

    def _row_to_listing(self, row: sqlite3.Row) -> dict[str, Any]:
        item = {key: row[key] for key in row.keys()}
        item["is_active"] = bool(item.get("is_active"))
        for column, expected in _JSON_LISTING_COLUMNS.items():
            item[column] = _load_json(item.get(column), expected, expected())
        return item

    def get_listing(self, source: str, source_listing_id: str) -> dict[str, Any] | None:
        with self._lock:
            row = self._conn.execute(
                "SELECT * FROM listings WHERE source = ? AND source_listing_id = ?",
                (source, source_listing_id),
            ).fetchone()
        return self._row_to_listing(row) if row is not None else None

    def list_listings(self, query: ListingQuery) -> tuple[list[dict[str, Any]], int]:
        where: list[str] = ["is_active = 1"]
        params: list[Any] = []

        if query.country:
            where.append("country = ?")
            params.append(query.country.strip().upper())
        if query.sources:
            placeholders = ", ".join("?" for _ in query.sources)
            where.append(f"source IN ({placeholders})")
            params.extend(query.sources)
        for column, value in (
            ("brand", query.brand),
            ("model", query.model),
            ("fuel", query.fuel),
            ("gearbox", query.gearbox),
            ("body_type", query.body_type),
        ):
            cleaned = clean_text(value)
            if cleaned:
                where.append(f"LOWER({column}) = LOWER(?)")
                params.append(cleaned)
        if query.min_price is not None:
            where.append("price IS NOT NULL AND price >= ?")
            params.append(query.min_price)
        if query.max_price is not None:
            where.append("price IS NOT NULL AND price <= ?")
            params.append(query.max_price)
        if query.min_year is not None:
            where.append("year IS NOT NULL AND year >= ?")
            params.append(query.min_year)
        if query.max_year is not None:
            where.append("year IS NOT NULL AND year <= ?")
            params.append(query.max_year)
        if query.min_mileage_km is not None:
            where.append("mileage_km IS NOT NULL AND mileage_km >= ?")
            params.append(query.min_mileage_km)
        if query.max_mileage_km is not None:
            where.append("mileage_km IS NOT NULL AND mileage_km <= ?")
            params.append(query.max_mileage_km)
        if query.updated_since is not None:
            where.append("last_seen_at >= ?")
            params.append(_iso(query.updated_since))

        for token in query.query.split():
            escaped = token.lower().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
            where.append(
                "(LOWER(COALESCE(title,'') || ' ' || COALESCE(brand,'') || ' ' || COALESCE(model,'') "
                "|| ' ' || COALESCE(version,'') || ' ' || COALESCE(description,'') || ' ' || "
                "COALESCE(fuel,'') || ' ' || COALESCE(gearbox,'') || ' ' || COALESCE(location,'')) "
                "LIKE ? ESCAPE '\\')"
            )
            params.append(f"%{escaped}%")

        where_sql = " AND ".join(where)
        order_sql = _LISTING_ORDER_BY.get(query.sort, _LISTING_ORDER_BY["recent"])
        with self._lock:
            total = self._conn.execute(
                f"SELECT COUNT(*) AS n FROM listings WHERE {where_sql}", params
            ).fetchone()["n"]
            offset = (query.page - 1) * query.page_size
            rows = self._conn.execute(
                f"SELECT * FROM listings WHERE {where_sql} ORDER BY {order_sql} LIMIT ? OFFSET ?",
                params + [query.page_size, offset],
            ).fetchall()
        return [self._row_to_listing(row) for row in rows], int(total)

    def list_listings_batch(self, limit: int = 100, offset: int = 0) -> list[dict[str, Any]]:
        """Stable batch iteration used by export/sync jobs (includes inactive rows)."""
        limit = max(1, min(limit, 1000))
        offset = max(0, offset)
        with self._lock:
            rows = self._conn.execute(
                "SELECT * FROM listings ORDER BY source ASC, source_listing_id ASC LIMIT ? OFFSET ?",
                (limit, offset),
            ).fetchall()
        return [self._row_to_listing(row) for row in rows]

    def price_history(self, source: str, source_listing_id: str, limit: int = 200) -> list[dict[str, Any]]:
        with self._lock:
            rows = self._conn.execute(
                "SELECT id, price, currency, observed_at FROM price_history "
                "WHERE source = ? AND source_listing_id = ? ORDER BY observed_at ASC, id ASC LIMIT ?",
                (source, source_listing_id, max(1, min(limit, 500))),
            ).fetchall()
        return [dict(row) for row in rows]

    # -------------------------------------------------------------- scrape runs
    def create_scrape_run(self, source: str, country: str, query: str, started_at: datetime) -> int:
        with self._lock:
            cursor = self._conn.execute(
                "INSERT INTO scrape_runs (source, country, query, status, started_at) "
                "VALUES (?, ?, ?, 'running', ?)",
                (source, country, query, _iso(started_at)),
            )
            self._conn.commit()
            return int(cursor.lastrowid)

    def finish_scrape_run(
        self,
        run_id: int,
        *,
        status: str,
        pages_fetched: int,
        listings_seen: int,
        listings_created: int,
        listings_updated: int,
        listings_duplicates: int = 0,
        price_changes: int,
        error: str | None,
        finished_at: datetime,
    ) -> None:
        with self._lock:
            self._conn.execute(
                "UPDATE scrape_runs SET status = ?, pages_fetched = ?, listings_seen = ?, "
                "listings_created = ?, listings_updated = ?, listings_duplicates = ?, "
                "price_changes = ?, error = ?, finished_at = ? WHERE id = ?",
                (
                    status,
                    pages_fetched,
                    listings_seen,
                    listings_created,
                    listings_updated,
                    listings_duplicates,
                    price_changes,
                    error[:2000] if error else None,
                    _iso(finished_at),
                    run_id,
                ),
            )
            self._conn.commit()

    def list_scrape_runs(
        self,
        limit: int = 20,
        source: str | None = None,
        *,
        offset: int = 0,
        status: str | None = None,
    ) -> list[dict[str, Any]]:
        limit = max(1, min(limit, 100))
        offset = max(0, offset)
        where: list[str] = []
        params: list[Any] = []
        if source:
            where.append("source = ?")
            params.append(source)
        if status:
            where.append("status = ?")
            params.append(status)
        where_sql = f" WHERE {' AND '.join(where)}" if where else ""
        with self._lock:
            rows = self._conn.execute(
                f"SELECT * FROM scrape_runs{where_sql} ORDER BY id DESC LIMIT ? OFFSET ?",
                params + [limit, offset],
            ).fetchall()
        return [dict(row) for row in rows]

    def count_scrape_runs(self, source: str | None = None, status: str | None = None) -> int:
        where: list[str] = []
        params: list[Any] = []
        if source:
            where.append("source = ?")
            params.append(source)
        if status:
            where.append("status = ?")
            params.append(status)
        where_sql = f" WHERE {' AND '.join(where)}" if where else ""
        with self._lock:
            row = self._conn.execute(
                f"SELECT COUNT(*) AS n FROM scrape_runs{where_sql}", params
            ).fetchone()
        return int(row["n"])

    def last_successful_scrapes(self) -> dict[str, str]:
        with self._lock:
            rows = self._conn.execute(
                "SELECT source, MAX(finished_at) AS last_success_at FROM scrape_runs "
                "WHERE status = 'ok' AND finished_at IS NOT NULL GROUP BY source"
            ).fetchall()
        return {str(row["source"]): str(row["last_success_at"]) for row in rows}

    def scrape_metrics_by_source(self) -> dict[str, dict[str, Any]]:
        """Latest run plus last successful completion, keyed by source."""
        with self._lock:
            latest_rows = self._conn.execute(
                "SELECT r.source, r.status, r.started_at, r.finished_at FROM scrape_runs r "
                "JOIN (SELECT source, MAX(id) AS max_id FROM scrape_runs GROUP BY source) latest "
                "ON r.id = latest.max_id"
            ).fetchall()
            success_rows = self._conn.execute(
                "SELECT source, MAX(finished_at) AS last_success_at FROM scrape_runs "
                "WHERE status = 'ok' AND finished_at IS NOT NULL GROUP BY source"
            ).fetchall()
        metrics: dict[str, dict[str, Any]] = {}
        for row in latest_rows:
            metrics[str(row["source"])] = {
                "status": row["status"],
                "started_at": row["started_at"],
                "finished_at": row["finished_at"],
            }
        for row in success_rows:
            entry = metrics.setdefault(str(row["source"]), {})
            entry["last_success_at"] = row["last_success_at"]
        return metrics

    # ------------------------------------------------------------- source state
    def save_source_state(self, source: str, snapshot: dict[str, Any]) -> None:
        with self._lock:
            self._conn.execute(
                "INSERT INTO source_state (source, consecutive_failures, paused_until, slow_until, "
                "interval_multiplier, last_error, last_success_at, last_failure_at) "
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?) "
                "ON CONFLICT(source) DO UPDATE SET consecutive_failures = excluded.consecutive_failures, "
                "paused_until = excluded.paused_until, slow_until = excluded.slow_until, "
                "interval_multiplier = excluded.interval_multiplier, last_error = excluded.last_error, "
                "last_success_at = excluded.last_success_at, last_failure_at = excluded.last_failure_at",
                (
                    source,
                    int(snapshot.get("consecutive_failures") or 0),
                    float(snapshot.get("paused_until") or 0.0),
                    float(snapshot.get("slow_until") or 0.0),
                    float(snapshot.get("interval_multiplier") or 1.0),
                    str(snapshot.get("last_error") or ""),
                    snapshot.get("last_success_at"),
                    snapshot.get("last_failure_at"),
                ),
            )
            self._conn.commit()

    def list_source_states(self) -> list[dict[str, Any]]:
        with self._lock:
            rows = self._conn.execute("SELECT * FROM source_state ORDER BY source").fetchall()
        return [dict(row) for row in rows]

    # -------------------------------------------------------------- rate limits
    def save_rate_limit(self, source: str, next_allowed_at: float) -> None:
        with self._lock:
            self._conn.execute(
                "INSERT INTO rate_limit_state (source, next_allowed_at) VALUES (?, ?) "
                "ON CONFLICT(source) DO UPDATE SET next_allowed_at = excluded.next_allowed_at",
                (source, float(next_allowed_at)),
            )
            self._conn.commit()

    def load_rate_limits(self) -> dict[str, float]:
        with self._lock:
            rows = self._conn.execute(
                "SELECT source, next_allowed_at FROM rate_limit_state"
            ).fetchall()
        return {str(row["source"]): float(row["next_allowed_at"] or 0.0) for row in rows}

    # -------------------------------------------------------------------- stats
    def stats(self) -> dict[str, Any]:
        with self._lock:
            total = self._conn.execute(
                "SELECT COUNT(*) AS n FROM listings WHERE is_active = 1"
            ).fetchone()["n"]
            by_source = [
                dict(row)
                for row in self._conn.execute(
                    "SELECT source, COUNT(*) AS listings FROM listings WHERE is_active = 1 "
                    "GROUP BY source ORDER BY source"
                ).fetchall()
            ]
            runs_total = self._conn.execute("SELECT COUNT(*) AS n FROM scrape_runs").fetchone()["n"]
            last_run = self._conn.execute(
                "SELECT * FROM scrape_runs ORDER BY id DESC LIMIT 1"
            ).fetchone()
            price_points = self._conn.execute(
                "SELECT COUNT(*) AS n FROM price_history"
            ).fetchone()["n"]
            alerts_total = self._conn.execute("SELECT COUNT(*) AS n FROM alert_rules").fetchone()["n"]
            alert_events_total = self._conn.execute("SELECT COUNT(*) AS n FROM alert_events").fetchone()["n"]
        return {
            "listings_active": int(total),
            "listings_by_source": by_source,
            "price_history_points": int(price_points),
            "scrape_runs_total": int(runs_total),
            "alerts_total": int(alerts_total),
            "alert_events_total": int(alert_events_total),
            "last_run": dict(last_run) if last_run is not None else None,
            "last_successful_scrapes": self.last_successful_scrapes(),
        }

    # ------------------------------------------------------------------- alerts
    @staticmethod
    def _alert_data(data: dict[str, Any]) -> dict[str, Any]:
        result: dict[str, Any] = {}
        for column in _ALERT_COLUMNS:
            value = data.get(column)
            if column == "user_id":
                value = str(value or "").strip()
            elif column == "language":  # Rules saved before the Dutch app have none.
                value = str(value or "fr").strip()
            elif column in _ALERT_JSON_COLUMNS:
                value = _dump_json(value, _ALERT_JSON_COLUMNS[column]())
            elif column == "enabled":
                value = 1 if value else 0
            elif isinstance(value, str):
                value = value.strip()
            result[column] = value
        return result

    @staticmethod
    def _alert_row(row: sqlite3.Row | None) -> dict[str, Any] | None:
        if row is None:
            return None
        item = dict(row)
        for column, expected in _ALERT_JSON_COLUMNS.items():
            item[column] = _load_json(item.get(column), expected, expected())
        item["enabled"] = bool(item.get("enabled"))
        return item

    def create_alert(self, data: dict[str, Any]) -> int:
        values = self._alert_data(data)
        now = _iso(utcnow())
        columns = [*_ALERT_COLUMNS, "created_at", "updated_at"]
        with self._lock:
            cursor = self._conn.execute(
                f"INSERT INTO alert_rules ({', '.join(columns)}) VALUES ({', '.join('?' for _ in columns)})",
                tuple(values[column] for column in _ALERT_COLUMNS) + (now, now),
            )
            self._conn.commit()
            return int(cursor.lastrowid)

    def put_alert(self, alert_id: int, data: dict[str, Any]) -> None:
        """Create or replace a rule under a given id (rules kept outside this database)."""
        values = self._alert_data(data)
        now = _iso(utcnow())
        columns = ["id", *_ALERT_COLUMNS, "created_at", "updated_at"]
        updates = ", ".join(f"{column} = excluded.{column}" for column in columns[1:])
        with self._lock:
            self._conn.execute(
                f"INSERT INTO alert_rules ({', '.join(columns)}) VALUES ({', '.join('?' for _ in columns)}) "
                f"ON CONFLICT(id) DO UPDATE SET {updates}",
                (
                    alert_id,
                    *(values[column] for column in _ALERT_COLUMNS),
                    data.get("created_at") or now,
                    data.get("updated_at") or now,
                ),
            )
            self._conn.commit()

    def get_alert(self, alert_id: int) -> dict[str, Any] | None:
        with self._lock:
            row = self._conn.execute("SELECT * FROM alert_rules WHERE id = ?", (alert_id,)).fetchone()
        return self._alert_row(row)

    def list_alerts(
        self,
        *,
        limit: int = 50,
        offset: int = 0,
        enabled: bool | None = None,
        user_id: str | None = None,
    ) -> tuple[list[dict[str, Any]], int]:
        limit = max(1, min(limit, 100))
        offset = max(0, offset)
        clauses: list[str] = []
        params: list[Any] = []
        if enabled is not None:
            clauses.append("enabled = ?")
            params.append(1 if enabled else 0)
        if user_id is not None:
            clauses.append("user_id = ?")
            params.append(user_id)
        where = f" WHERE {' AND '.join(clauses)}" if clauses else ""
        with self._lock:
            total = self._conn.execute(
                f"SELECT COUNT(*) AS n FROM alert_rules{where}", params
            ).fetchone()["n"]
            rows = self._conn.execute(
                f"SELECT * FROM alert_rules{where} ORDER BY id DESC LIMIT ? OFFSET ?",
                params + [limit, offset],
            ).fetchall()
        return [self._alert_row(row) for row in rows if row is not None], int(total)

    def list_enabled_alerts(self) -> list[dict[str, Any]]:
        with self._lock:
            rows = self._conn.execute(
                "SELECT * FROM alert_rules WHERE enabled = 1 ORDER BY id ASC"
            ).fetchall()
        return [self._alert_row(row) for row in rows if row is not None]

    def update_alert(self, alert_id: int, data: dict[str, Any]) -> dict[str, Any] | None:
        values = self._alert_data(data)
        now = _iso(utcnow())
        assignments = ", ".join(f"{column} = ?" for column in _ALERT_COLUMNS)
        with self._lock:
            cursor = self._conn.execute(
                f"UPDATE alert_rules SET {assignments}, updated_at = ? WHERE id = ?",
                tuple(values[column] for column in _ALERT_COLUMNS) + (now, alert_id),
            )
            self._conn.commit()
            if cursor.rowcount == 0:
                return None
        return self.get_alert(alert_id)

    def delete_alert(self, alert_id: int) -> bool:
        with self._lock:
            self._conn.execute("DELETE FROM alert_events WHERE alert_id = ?", (alert_id,))
            cursor = self._conn.execute("DELETE FROM alert_rules WHERE id = ?", (alert_id,))
            self._conn.commit()
            return cursor.rowcount > 0

    def mark_alert_triggered(self, alert_id: int, triggered_at: str | None = None) -> None:
        timestamp = triggered_at or _iso(utcnow())
        with self._lock:
            self._conn.execute(
                "UPDATE alert_rules SET last_triggered_at = ? WHERE id = ?",
                (timestamp, alert_id),
            )
            self._conn.commit()

    def create_alert_event(
        self,
        *,
        alert_id: int,
        channel: str,
        source: str,
        source_listing_id: str,
        title: str,
        listing_url: str,
        price: float | None,
        currency: str,
        status: str = "pending",
        error: str = "",
        created_at: str | None = None,
        delivered_at: str | None = None,
    ) -> int | None:
        """Insert one delivery row per (alert, channel, listing); returns None on duplicate."""
        timestamp = created_at or _iso(utcnow())
        with self._lock:
            cursor = self._conn.execute(
                "INSERT OR IGNORE INTO alert_events (alert_id, channel, source, source_listing_id, "
                "title, listing_url, price, currency, status, error, created_at, delivered_at) "
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                (
                    alert_id,
                    channel,
                    source,
                    source_listing_id,
                    title,
                    listing_url,
                    price,
                    currency,
                    status,
                    error[:1000],
                    timestamp,
                    delivered_at,
                ),
            )
            self._conn.commit()
            if cursor.rowcount == 0:
                return None
            return int(cursor.lastrowid)

    def finish_alert_event(
        self,
        event_id: int,
        *,
        status: str,
        error: str = "",
        delivered_at: str | None = None,
    ) -> None:
        with self._lock:
            self._conn.execute(
                "UPDATE alert_events SET status = ?, error = ?, delivered_at = ? WHERE id = ?",
                (status, error[:1000], delivered_at, event_id),
            )
            self._conn.commit()

    def list_alert_events(
        self,
        *,
        alert_id: int | None = None,
        status: str | None = None,
        limit: int = 20,
        offset: int = 0,
        user_id: str | None = None,
    ) -> tuple[list[dict[str, Any]], int]:
        limit = max(1, min(limit, 100))
        offset = max(0, offset)
        where: list[str] = []
        params: list[Any] = []
        if alert_id is not None:
            where.append("alert_id = ?")
            params.append(alert_id)
        if status:
            where.append("status = ?")
            params.append(status)
        join = ""
        if user_id is not None:
            join = " JOIN alert_rules ON alert_rules.id = alert_events.alert_id"
            where.append("alert_rules.user_id = ?")
            params.append(user_id)
        where_sql = f" WHERE {' AND '.join(where)}" if where else ""
        with self._lock:
            total = self._conn.execute(
                f"SELECT COUNT(*) AS n FROM alert_events{join}{where_sql}", params
            ).fetchone()["n"]
            rows = self._conn.execute(
                "SELECT alert_events.*, seen.image_url, seen.year, seen.mileage_km "
                f"FROM alert_events{join} LEFT JOIN listings AS seen "
                "ON seen.source = alert_events.source "
                "AND seen.source_listing_id = alert_events.source_listing_id"
                f"{where_sql} "
                "ORDER BY alert_events.id DESC LIMIT ? OFFSET ?",
                params + [limit, offset],
            ).fetchall()
        return [dict(row) for row in rows], int(total)
