"""Find the adverts published in the last minute on the 2ememain / 2dehands / Marktplaats pages.

The default order of these category pages is not "newest first": paid adverts fill the first
pages (about 50 pages on 2ememain in December 2026), then come the free ones, newest first.
The sort by date asks for a login and /lrp/api/search is closed by robots.txt, so the scanner
finds the page where the free adverts start ("the front") and reads only that page afterwards.
Advert numbers grow with time, which is how the front is recognised.
"""

from __future__ import annotations

import statistics
from collections import OrderedDict
from dataclasses import dataclass, field
from typing import Awaitable, Callable

from ..models import Listing

LoadPage = Callable[[int], Awaitable[list[Listing]]]

MAX_PAGE = 167  # the sites stop at 5000 results
COARSE_STEP = 6
MAX_SEEN = 600
MAX_EXTRA_PAGES = 3
MAX_KEPT_PAGES = 8


class FrontNotFound(RuntimeError):
    """The page where the newest free adverts start could not be located."""


def _raw(listing: Listing) -> dict:
    raw = (listing.extra or {}).get("raw")
    return raw if isinstance(raw, dict) else {}


def is_paid(listing: Listing) -> bool:
    return str(_raw(listing).get("priorityProduct") or "NONE").upper() != "NONE"


def advert_number(listing: Listing) -> int | None:
    """Number of a free advert ("m2480255472" -> 2480255472); None for paid or partner adverts."""
    item_id = str(listing.source_listing_id or "")
    if is_paid(listing) or not item_id.startswith("m") or not item_id[1:].isdigit():
        return None
    return int(item_id[1:])


def _numbers(listings: list[Listing]) -> list[int]:
    return [number for number in map(advert_number, listings) if number is not None]


@dataclass
class FrontState:
    page: int | None = None
    # Adverts older than this are never reported: they only moved up from deeper pages.
    floor: int = 0
    seen: OrderedDict[int, None] = field(default_factory=OrderedDict)

    @property
    def primed(self) -> bool:
        return bool(self.seen)

    def holds_front(self, numbers: list[int]) -> bool:
        newest = max(self.seen, default=0)
        return any(number in self.seen or number > newest for number in numbers)

    def remember(self, numbers: list[int]) -> None:
        for number in numbers:
            if number >= self.floor:
                self.seen[number] = None
        if len(self.seen) > MAX_SEEN:
            kept = sorted(self.seen)[-MAX_SEEN:]
            self.seen = OrderedDict.fromkeys(kept)
            self.floor = kept[0]


class NewestScanner:
    def __init__(self, load: LoadPage, state: FrontState):
        self._load = load
        self._state = state
        # A page weighs several hundred kB once parsed: keep a few, and only the top number of the others.
        self._pages: OrderedDict[int, list[Listing]] = OrderedDict()
        self._tops: dict[int, int] = {}

    async def _page(self, page: int) -> list[Listing]:
        if page not in self._pages:
            listings = await self._load(page)
            self._pages[page] = listings
            self._tops[page] = max(_numbers(listings), default=0)
            while len(self._pages) > MAX_KEPT_PAGES:
                self._pages.popitem(last=False)
        return self._pages[page]

    async def _top(self, page: int) -> int:
        if page not in self._tops:
            await self._page(page)
        return self._tops[page]

    async def scan(self) -> list[Listing]:
        """New free adverts since the last scan. The first scan only learns what is online."""
        state = self._state
        if not state.primed:
            state.page = await self._locate()
            await self._prime(state.page)
            return []
        page = await self._track()
        if page is None:
            page = await self._locate()
        state.page = page
        return await self._collect(page)

    async def _locate(self) -> int:
        samples: list[tuple[int, int]] = []
        for page in range(1, MAX_PAGE + 1, COARSE_STEP):
            listings = await self._page(page)
            if not listings:
                break
            # No early stop: a long run of yesterday's adverts can come before today's.
            samples.append((await self._top(page), page))
        candidates = [sample for sample in sorted(samples, reverse=True)[:2] if sample[0]]
        if not candidates:
            raise FrontNotFound("no free advert found on the sampled pages")
        fronts = [await self._refine(page) for _, page in candidates]
        return max(fronts)[1]

    async def _refine(self, page: int) -> tuple[int, int]:
        """First page of the run of recent adverts that `page` belongs to."""
        low, high = max(0, page - COARSE_STEP), page
        while high - low > 1:
            middle = (low + high) // 2
            if await self._top(middle) >= await self._top(high):
                high = middle
            else:
                low = middle
        return await self._top(high), high

    async def _prime(self, page: int) -> None:
        numbers = _numbers(await self._page(page))
        run = numbers[numbers.index(max(numbers)) :]
        if len(run) < 5:
            run += _numbers(await self._page(page + 1))
        # The median leaves out the odd old advert mixed into the run.
        self._state.floor = int(statistics.median_low(run))
        self._state.remember(run)

    async def _track(self) -> int | None:
        """The front moves by a page or two as paid adverts come and go."""
        page = self._state.page or 1
        for candidate in (page, page + 1, page - 1, page + 2, page - 2):
            if 1 <= candidate <= MAX_PAGE and self._state.holds_front(_numbers(await self._page(candidate))):
                return candidate
        return None

    async def _collect(self, page: int) -> list[Listing]:
        state = self._state
        pages = [page]
        # The front may start on the page before, or new adverts may spill onto the next one.
        for _ in range(MAX_EXTRA_PAGES):
            numbers = _numbers(await self._page(pages[0]))
            if pages[0] == 1 or (numbers and not state.holds_front(numbers[:1])):
                break
            if not state.holds_front(_numbers(await self._page(pages[0] - 1))):
                break
            pages.insert(0, pages[0] - 1)
        newest = max(state.seen)
        for _ in range(MAX_EXTRA_PAGES):
            numbers = _numbers(await self._page(pages[-1]))
            if pages[-1] >= MAX_PAGE or not numbers or numbers[-1] <= newest:
                break
            pages.append(pages[-1] + 1)

        fresh: dict[int, Listing] = {}
        for current in pages:
            for listing in await self._page(current):
                number = advert_number(listing)
                if number is not None and number > state.floor and number not in state.seen:
                    fresh.setdefault(number, listing)
        state.page = pages[0]
        state.remember(list(fresh))
        return [fresh[number] for number in sorted(fresh)]
