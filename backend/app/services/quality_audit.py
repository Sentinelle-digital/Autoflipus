from __future__ import annotations

import logging
import random
from typing import Any

from ..core.quality import QualityAction, check
from ..storage.repository import Repository

logger = logging.getLogger(__name__)


async def audit_listings(
    repository: Repository,
    *,
    firestore_sync: Any = None,
    sample: int | None = None,
    rng: random.Random | None = None,
    current_year: int | None = None,
) -> dict[str, Any]:
    """Quality agent over stored listings: rejected ones are deactivated (and hidden in Firestore).

    ``sample`` audits a random subset of the active listings instead of all of them.
    """
    rows = repository.list_active_listings()
    if sample is not None and 0 < sample < len(rows):
        rows = (rng or random.Random()).sample(rows, sample)
    reasons: dict[str, int] = {}
    suspect = 0
    rejected_rows: list[dict[str, Any]] = []
    for row in rows:
        verdict = check(row, current_year)
        if verdict.action == QualityAction.SUSPECT:
            suspect += 1
        elif verdict.action == QualityAction.REJECT:
            reasons[verdict.reason] = reasons.get(verdict.reason, 0) + 1
            rejected_rows.append(row)
            logger.info(
                "listing_rejected_by_audit",
                extra={
                    "event": "listing_rejected_by_audit",
                    "source": row.get("source"),
                    "source_id": row.get("source_listing_id"),
                    "reason": verdict.reason,
                },
            )
    deactivated = repository.deactivate_listings(
        [(row["source"], row["source_listing_id"]) for row in rejected_rows]
    )
    for row in rejected_rows:
        row["is_active"] = False

    firestore: dict[str, Any] = {"enabled": False, "synced": 0, "failed": 0}
    if firestore_sync is not None and getattr(firestore_sync, "enabled", True):
        firestore = {"enabled": True, "synced": 0, "failed": 0}
        if rejected_rows:
            # The app skips documents with isActive == false, so re-writing them hides them.
            firestore.update(await firestore_sync.sync_listings(rejected_rows))

    return {
        "checked": len(rows),
        "rejected": len(rejected_rows),
        "deactivated": deactivated,
        "suspect": suspect,
        "reasons": dict(sorted(reasons.items(), key=lambda item: (-item[1], item[0]))),
        "firestore": firestore,
    }
