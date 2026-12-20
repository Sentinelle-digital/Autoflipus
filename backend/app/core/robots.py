from __future__ import annotations

import asyncio
import re
import time
from dataclasses import dataclass, field
from typing import Awaitable, Callable
from urllib.parse import urlparse


def _pattern_to_regex(pattern: str) -> re.Pattern[str]:
    anchored = pattern.endswith("$")
    body = pattern[:-1] if anchored else pattern
    regex = "".join(".*" if c == "*" else re.escape(c) for c in body)
    return re.compile("^" + regex + ("$" if anchored else ""), re.S)


@dataclass
class RobotsRules:
    rules: list[tuple[bool, str]] = field(default_factory=list)
    crawl_delay: float | None = None

    @classmethod
    def allow_all(cls) -> "RobotsRules":
        return cls()

    @classmethod
    def disallow_all(cls) -> "RobotsRules":
        return cls(rules=[(False, "/")])

    def can_fetch(self, path_and_query: str) -> bool:
        target = path_and_query or "/"
        best_len = -1
        best_allow = True
        for allow, pattern in self.rules:
            if not pattern:
                continue
            if not _pattern_to_regex(pattern).match(target):
                continue
            specificity = len(pattern)
            if specificity > best_len or (specificity == best_len and allow):
                best_len = specificity
                best_allow = allow
        return best_allow if best_len >= 0 else True


def parse_robots_txt(text: str, user_agent: str) -> RobotsRules:
    """Parse robots.txt groups and select rules for *user_agent* (product token)."""
    groups: list[tuple[list[str], list[tuple[bool, str]], float | None]] = []
    agents: list[str] = []
    rules: list[tuple[bool, str]] = []
    delay: float | None = None

    def flush() -> None:
        nonlocal agents, rules, delay
        if agents:
            groups.append((agents, rules, delay))
        agents, rules, delay = [], [], None

    for raw_line in text.splitlines():
        line = raw_line.split("#", 1)[0].strip()
        if not line:
            continue
        if ":" not in line:
            continue
        key, value = line.split(":", 1)
        key = key.strip().lower()
        value = value.strip()
        if key == "user-agent":
            if rules:
                flush()
            agents.append(value.lower())
        elif key in ("allow", "disallow"):
            if agents:
                rules.append((key == "allow", value))
        elif key == "crawl-delay" and agents:
            try:
                delay = float(value)
            except ValueError:
                pass
    flush()

    token = user_agent.strip().lower().split("/", 1)[0]
    specific = [g for g in groups if any(a.split("/", 1)[0] == token for a in g[0])]
    wildcard = [g for g in groups if "*" in g[0]]
    selected = specific or wildcard
    merged_rules: list[tuple[bool, str]] = []
    merged_delay: float | None = None
    for _, group_rules, group_delay in selected:
        merged_rules.extend(group_rules)
        if group_delay is not None:
            merged_delay = group_delay
    return RobotsRules(rules=merged_rules, crawl_delay=merged_delay)


RobotsFetcher = Callable[[str], Awaitable[tuple[int, str]]]


class RobotsService:
    """Caches robots.txt per origin and enforces it for every fetched URL."""

    def __init__(
        self,
        fetch_robots: RobotsFetcher,
        user_agent: str,
        ttl_seconds: int = 3600,
        enabled: bool = True,
        clock: Callable[[], float] = time.monotonic,
    ):
        self._fetch_robots = fetch_robots
        self._user_agent = user_agent
        self._ttl = ttl_seconds
        self._enabled = enabled
        self._clock = clock
        self._cache: dict[str, tuple[float, RobotsRules]] = {}
        self._locks: dict[str, asyncio.Lock] = {}

    def clear_cache(self) -> None:
        self._cache.clear()

    async def rules_for(self, url: str) -> RobotsRules:
        parsed = urlparse(url)
        origin = f"{parsed.scheme}://{parsed.netloc}"
        now = self._clock()
        cached = self._cache.get(origin)
        if cached and cached[0] > now:
            return cached[1]
        lock = self._locks.setdefault(origin, asyncio.Lock())
        async with lock:
            cached = self._cache.get(origin)
            if cached and cached[0] > self._clock():
                return cached[1]
            rules = await self._load(origin)
            self._cache[origin] = (self._clock() + self._ttl, rules)
            return rules

    async def _load(self, origin: str) -> RobotsRules:
        robots_url = origin + "/robots.txt"
        try:
            status, text = await self._fetch_robots(robots_url)
        except Exception:
            # Conservative: if robots.txt cannot be read, do not crawl that origin.
            return RobotsRules.disallow_all()
        if status in (401, 403):
            return RobotsRules.disallow_all()
        if 400 <= status < 500:
            # RFC 9309: unavailable robots.txt (404 etc.) means no restrictions.
            return RobotsRules.allow_all()
        if not (200 <= status < 300):
            return RobotsRules.disallow_all()
        return parse_robots_txt(text, self._user_agent)

    async def is_allowed(self, url: str) -> bool:
        if not self._enabled:
            return True
        parsed = urlparse(url)
        if not parsed.scheme or not parsed.netloc:
            return False
        rules = await self.rules_for(url)
        target = parsed.path or "/"
        if parsed.query:
            target += "?" + parsed.query
        return rules.can_fetch(target)
