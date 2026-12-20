import pytest

from app.core.robots import RobotsRules, RobotsService, parse_robots_txt


def test_robots_parsing_respects_groups_wildcards_and_longest_match():
    text = """
    User-agent: Googlebot
    Disallow: /

    User-agent: *
    Disallow: /private/
    Allow: /private/public/
    Disallow: /fr/lst?
    Disallow: /*/api/search*
    Crawl-delay: 5
    """
    rules = parse_robots_txt(text, "AutoFlipBot/1.0")
    assert not rules.can_fetch("/private/secret")
    assert rules.can_fetch("/private/public/page")
    assert not rules.can_fetch("/fr/lst?atype=C&cy=B")
    assert rules.can_fetch("/fr/lst")
    assert not rules.can_fetch("/x/api/search/abc")
    assert rules.can_fetch("/fr/offres/audi-q2")
    assert rules.crawl_delay == 5.0

    google_rules = parse_robots_txt(text, "Googlebot/2.1")
    assert not google_rules.can_fetch("/fr/offres/audi-q2")


def test_robots_shared_group_for_several_user_agents():
    text = "User-agent: BotA\nUser-agent: BotB\nDisallow: /x\n\nUser-agent: *\nDisallow: /y\n"
    assert not parse_robots_txt(text, "BotB/1.0").can_fetch("/x")
    assert parse_robots_txt(text, "BotB/1.0").can_fetch("/y")
    assert not parse_robots_txt(text, "Another/1.0").can_fetch("/y")
    assert parse_robots_txt(text, "Another/1.0").can_fetch("/x")


def test_empty_disallow_allows_everything():
    rules = parse_robots_txt("User-agent: *\nDisallow:\n", "AutoFlipBot/1.0")
    assert rules.can_fetch("/anything")
    assert RobotsRules.allow_all().can_fetch("/anything")
    assert not RobotsRules.disallow_all().can_fetch("/anything")


@pytest.mark.asyncio
async def test_robots_service_enforces_and_caches_per_origin():
    calls = []
    now = [100.0]

    async def fetch(url: str) -> tuple[int, str]:
        calls.append(url)
        return 200, "User-agent: *\nDisallow: /fr/lst?\n"

    service = RobotsService(fetch, "AutoFlipBot/1.0", ttl_seconds=60, clock=lambda: now[0])
    assert not await service.is_allowed("https://www.autoscout24.be/fr/lst?atype=C&cy=B")
    assert await service.is_allowed("https://www.autoscout24.be/fr/offres/abc")
    assert calls == ["https://www.autoscout24.be/robots.txt"]

    now[0] += 61
    assert not await service.is_allowed("https://www.autoscout24.be/fr/lst?x=1")
    assert len(calls) == 2


@pytest.mark.asyncio
async def test_robots_service_statuses_and_failures_are_conservative():
    async def fetch_404(url: str) -> tuple[int, str]:
        return 404, ""

    async def fetch_500(url: str) -> tuple[int, str]:
        return 500, "error"

    async def fetch_forbidden(url: str) -> tuple[int, str]:
        return 403, ""

    async def fetch_error(url: str) -> tuple[int, str]:
        raise RuntimeError("network down")

    allow = RobotsService(fetch_404, "AutoFlipBot/1.0", clock=lambda: 0.0)
    assert await allow.is_allowed("https://example.test/listing/1")

    for fetcher in (fetch_500, fetch_forbidden, fetch_error):
        service = RobotsService(fetcher, "AutoFlipBot/1.0", clock=lambda: 0.0)
        assert not await service.is_allowed("https://example.test/listing/1")

    calls = []

    async def fetch_should_not_run(url: str) -> tuple[int, str]:
        calls.append(url)
        return 200, "User-agent: *\nDisallow: /\n"

    disabled = RobotsService(fetch_should_not_run, "AutoFlipBot/1.0", enabled=False)
    assert await disabled.is_allowed("https://example.test/anything")
    assert calls == []
