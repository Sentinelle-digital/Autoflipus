from __future__ import annotations

import argparse
import asyncio
import json
from typing import Any

from .config import get_settings
from .core.logging import configure_logging
from .runtime import build_runtime
from .services.quality_audit import audit_listings
from .services.scheduler import split_csv


def _print(payload: Any) -> None:
    print(json.dumps(payload, ensure_ascii=False, indent=2, default=str))


async def _run(args: argparse.Namespace) -> None:
    settings = get_settings()
    if args.db:
        settings = settings.model_copy(update={"database_path": args.db})
    runtime = build_runtime(settings)
    try:
        if args.command == "sources":
            _print(runtime.service.sources_info())
        elif args.command == "stats":
            _print(runtime.repository.stats())
        elif args.command == "scrape":
            summaries = await runtime.service.scrape_many(
                sources=split_csv(args.sources) or None,
                countries=split_csv(args.countries),
                query=args.query,
                max_pages=args.max_pages,
            )
            _print([summary.model_dump(mode="json") for summary in summaries])
        elif args.command == "sync-firestore":
            if runtime.firestore_sync is None:
                _print({"enabled": False, "synced": 0, "failed": 0})
            else:
                _print(await runtime.firestore_sync.sync_all(limit=args.limit))
        elif args.command == "audit":
            _print(
                await audit_listings(
                    runtime.repository,
                    firestore_sync=runtime.firestore_sync,
                    sample=args.sample,
                )
            )
        else:  # pragma: no cover - argparse prevents this
            raise SystemExit(2)
    finally:
        await runtime.aclose()


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        prog="autoflip-scraper",
        description="AutoFlip Pro scraping backend CLI",
    )
    parser.add_argument("--db", help="Override AUTOFLIP_DATABASE_PATH")
    parser.add_argument("--log-level", default=None, help="Override AUTOFLIP_LOG_LEVEL")
    sub = parser.add_subparsers(dest="command", required=True)

    sub.add_parser("sources", help="List configured source adapters and their health")
    sub.add_parser("stats", help="Show stored listing and scrape-run statistics")

    scrape = sub.add_parser("scrape", help="Run one scrape cycle")
    scrape.add_argument("--sources", default="", help="Comma-separated source names (default: all)")
    scrape.add_argument("--countries", default="", help="Comma-separated ISO country codes (default: source default)")
    scrape.add_argument("--query", default="", help="Optional local text filter")
    scrape.add_argument("--max-pages", type=int, default=1, help="Pages per source (capped by AUTOFLIP_MAX_PAGES_PER_RUN)")
    sync_firestore = sub.add_parser(
        "sync-firestore",
        help="Mirror stored listings to Firestore (requires AUTOFLIP_FIRESTORE_SYNC_ENABLED=true)",
    )
    sync_firestore.add_argument("--limit", type=int, default=None, help="Maximum listings to sync (default: all)")
    audit = sub.add_parser(
        "audit",
        help="Quality agent: deactivate stored listings that are not vehicles for sale (and hide them in Firestore)",
    )
    audit.add_argument("--sample", type=int, default=None, help="Audit a random sample of N active listings (default: all)")
    return parser


def main(argv: list[str] | None = None) -> None:
    parser = build_parser()
    args = parser.parse_args(argv)
    settings = get_settings()
    configure_logging(args.log_level or settings.log_level, settings.log_json, force=True)
    asyncio.run(_run(args))


if __name__ == "__main__":
    main()
