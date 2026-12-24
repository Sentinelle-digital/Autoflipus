import asyncio
import json

import httpx
import pytest
from fastapi.testclient import TestClient

from app.main import create_app
from app.services.ai import AiRefused, AiService, AiUnavailable
from app.services.ai_tasks import TASKS
from app.services.entitlements import AI_SPENDING_COLLECTION, EntitlementService
from tests.helpers import QueueFetcher, make_settings
from tests.test_billing import FakeProvider, FakeVerifier

NOW = 1_800_000_000.0
DAY = "2027-01-15"
LISTING = TASKS["listing"].payload(text="Golf 7, 12.000 €", source="2ememain")
OFFER = TASKS["negotiation"].payload(vehicle="Golf 7", asking_price=12_000, target_price=11_000)
AUDIT = TASKS["audit"].payload(listings=[{"id": "1", "title": "Golf"}])


class Firestore:
    """Documents by path, with the conditions and increments of the real commits."""

    def __init__(self):
        self.documents: dict[str, dict] = {}
        self.versions: dict[str, int] = {}

    def plan(self, uid, plan="FREE", credits=0):
        self.documents[f"users/{uid}/entitlements/current"] = {
            "plan": {"stringValue": plan},
            "aiCredits": {"integerValue": str(credits)},
        }

    def number(self, path, name):
        return int(self.documents.get(path, {}).get(name, {}).get("integerValue", 0))

    def credits(self, uid):
        return self.number(f"users/{uid}/entitlements/current", "aiCredits")

    def used(self, uid):
        return self.number(f"users/{uid}/usage/{DAY}", "aiAnalyses")

    def __call__(self, request):
        path = request.url.path.partition("/documents")[2].lstrip("/")
        if path != ":commit":
            if path not in self.documents:
                return httpx.Response(404, json={})
            name = request.url.path.removeprefix("/v1/")
            version = f"v{self.versions.get(path, 0)}"
            return httpx.Response(200, json={"name": name, "fields": self.documents[path], "updateTime": version})
        writes = json.loads(request.content)["writes"]
        for write in writes:
            path = write["update"]["name"].partition("/documents/")[2]
            condition = write.get("currentDocument", {})
            if condition.get("exists") is False and path in self.documents:
                return httpx.Response(409, json={"error": {"status": "ALREADY_EXISTS"}})
            if condition.get("exists") is True and path not in self.documents:
                return httpx.Response(404, json={"error": {"status": "NOT_FOUND"}})
            if condition.get("updateTime") not in (None, f"v{self.versions.get(path, 0)}"):
                return httpx.Response(400, json={"error": {"status": "FAILED_PRECONDITION"}})
        for write in writes:
            path = write["update"]["name"].partition("/documents/")[2]
            document = self.documents.setdefault(path, {})
            document.update(write["update"]["fields"])
            for transform in write.get("updateTransforms", []):
                if "increment" in transform:
                    name = transform["fieldPath"]
                    total = self.number(path, name) + int(transform["increment"]["integerValue"])
                    document[name] = {"integerValue": str(total)}
            self.versions[path] = self.versions.get(path, 0) + 1
        return httpx.Response(200, json={})


class Gemini:
    def __init__(self):
        self.calls = []
        self.status = 200
        self.text = '{"brand": "Volkswagen"}'
        self.timeout = False

    def __call__(self, request):
        self.calls.append(request.url.path.rpartition("/")[2])
        if self.timeout:
            raise httpx.ReadTimeout("slow")
        if self.status != 200:
            return httpx.Response(self.status, json={})
        return httpx.Response(
            200,
            json={
                "candidates": [{"content": {"parts": [{"text": self.text}]}}],
                "usageMetadata": {"promptTokenCount": 1000, "candidatesTokenCount": 200},
            },
        )


class World:
    def __init__(self, tmp_path, **settings):
        self.firestore, self.gemini = Firestore(), Gemini()
        self.settings = make_settings(
            tmp_path / "ai.db",
            **{"plan_enforcement_enabled": True, "ai_enabled": True, "gemini_api_key": "key",
               "trials_run_until": "2026-01-01", **settings},
        )
        self.entitlements = EntitlementService(
            self.settings,
            client=httpx.AsyncClient(transport=httpx.MockTransport(self.firestore)),
            token_provider=FakeProvider(),
        )
        self.ai = self.start()

    def start(self):
        ai = AiService(
            self.settings,
            self.entitlements,
            client=httpx.AsyncClient(transport=httpx.MockTransport(self.gemini)),
            clock=lambda: NOW,
        )
        return ai


@pytest.mark.asyncio
async def test_free_allowance_then_credits_then_refused(tmp_path):
    world = World(tmp_path)
    world.firestore.plan("u", credits=1)
    for _ in range(3):
        assert await world.ai.run("u", "listing", LISTING) == {"brand": "Volkswagen"}
    assert (world.firestore.used("u"), world.firestore.credits("u")) == (2, 0)
    with pytest.raises(AiRefused, match="daily_limit"):
        await world.ai.run("u", "listing", LISTING)
    assert len(world.gemini.calls) == 3


@pytest.mark.asyncio
async def test_many_calls_at_once_never_pass_the_limit(tmp_path):
    world = World(tmp_path)
    world.firestore.plan("u", credits=1)
    answers = await asyncio.gather(
        *(world.ai.run("u", "listing", LISTING) for _ in range(5)), return_exceptions=True
    )
    assert sum(isinstance(answer, dict) for answer in answers) == len(world.gemini.calls) <= 3
    assert world.firestore.used("u") <= 2 and world.firestore.credits("u") == 0


@pytest.mark.asyncio
async def test_pro_keeps_its_credits_and_only_pro_negotiates(tmp_path):
    world = World(tmp_path, ai_pro_daily_limit=3)
    world.firestore.plan("pro", "PRO", credits=4)
    world.firestore.plan("free")
    await world.ai.run("pro", "negotiation", OFFER)
    for _ in range(2):
        await world.ai.run("pro", "listing", LISTING)
    with pytest.raises(AiRefused, match="fair_use_limit"):
        await world.ai.run("pro", "listing", LISTING)
    assert world.firestore.credits("pro") == 4
    with pytest.raises(AiRefused, match="plan_upgrade_required"):
        await world.ai.run("free", "negotiation", OFFER)


@pytest.mark.asyncio
@pytest.mark.parametrize("failure", ["status", "text", "timeout"])
async def test_a_failure_of_google_is_given_back(tmp_path, failure):
    world = World(tmp_path, ai_free_daily_limit=1)
    world.firestore.plan("u", credits=1)
    await world.ai.run("u", "listing", LISTING)
    if failure == "status":
        world.gemini.status = 503
    elif failure == "text":
        world.gemini.text = "sorry"
    else:
        world.gemini.timeout = True
    with pytest.raises(AiUnavailable):
        await world.ai.run("u", "listing", LISTING)
    assert world.firestore.credits("u") == 1 and world.firestore.used("u") == 1
    assert len(world.gemini.calls) == 3  # The second model was tried too.


@pytest.mark.asyncio
async def test_failures_provoked_on_purpose_stop_being_free(tmp_path):
    world = World(tmp_path, ai_free_daily_limit=100)
    world.firestore.plan("u")
    world.gemini.text = "no"
    for _ in range(8):
        with pytest.raises(AiUnavailable):
            await world.ai.run("u", "listing", LISTING)
    assert world.firestore.used("u") == 3


@pytest.mark.asyncio
async def test_fake_accounts_together_cannot_pass_the_daily_budget_even_after_a_restart(tmp_path):
    # One analysis costs 1000 x 1.5 + 200 x 7.5 = 3000 millionths of a dollar.
    world = World(tmp_path, ai_free_daily_budget_usd=0.005)
    for index in range(4):
        world.firestore.plan(f"u{index}")
    world.firestore.plan("pro", "PRO")
    await world.ai.run("u0", "listing", LISTING)
    await world.ai.run("u1", "listing", LISTING)
    world.ai = world.start()
    with pytest.raises(AiRefused, match="free_budget_used"):
        await world.ai.run("u2", "listing", LISTING)
    assert world.firestore.used("u2") == 0
    assert world.firestore.number(f"{AI_SPENDING_COLLECTION}/{DAY}", "freeMicros") == 6000
    await world.ai.run("pro", "listing", LISTING)


@pytest.mark.asyncio
async def test_audits_have_their_own_limit(tmp_path):
    world = World(tmp_path, ai_free_daily_audits=1)
    world.firestore.plan("u")
    await world.ai.run("u", "audit", AUDIT)
    with pytest.raises(AiRefused, match="daily_limit"):
        await world.ai.run("u", "audit", AUDIT)
    assert world.firestore.used("u") == 0


@pytest.mark.asyncio
async def test_google_refusing_the_server_closes_ai(tmp_path):
    world = World(tmp_path)
    world.firestore.plan("u")
    world.gemini.status = 403
    await world.ai.check()
    assert world.ai.state == "refused"
    with pytest.raises(AiUnavailable, match="ai_not_configured"):
        await world.ai.run("u", "listing", LISTING)
    assert world.firestore.used("u") == 0


def make_client(world, **settings):
    return TestClient(
        create_app(
            world.settings.model_copy(update=settings),
            fetcher=QueueFetcher([]),
            entitlements=world.entitlements,
            token_verifier=FakeVerifier(),
            ai=world.ai,
        )
    )


def test_ai_is_off_unless_it_is_turned_on(tmp_path):
    world = World(tmp_path, ai_enabled=False)
    headers = {"X-API-Key": "test-secret", "Authorization": "Bearer u"}
    with make_client(world) as client:
        assert client.get("/health").json()["ai"] == "off"
        answer = client.post("/v1/ai/listing", json={"text": "Golf"}, headers=headers)
        assert (answer.status_code, answer.json()["detail"]) == (503, "ai_not_configured")
    assert world.gemini.calls == []


def test_route_checks_the_account_the_size_and_the_pace(tmp_path):
    world = World(tmp_path, ai_requests_per_minute=4)
    world.firestore.plan("u")
    headers = {"X-API-Key": "test-secret", "Authorization": "Bearer u"}
    with make_client(world) as client:
        assert client.post("/v1/ai/listing", json={"text": "Golf"}, headers={"X-API-Key": "test-secret"}).status_code == 401
        assert client.post("/v1/ai/listing", json={"text": "Golf"}, headers=headers).json() == {
            "result": {"brand": "Volkswagen"}
        }
        assert client.post("/v1/ai/listing", json={"prompt": "poem"}, headers=headers).status_code == 422
        assert client.post("/v1/ai/listing", content=b"x" * 3_200_000, headers=headers).status_code == 413
        assert client.post("/v1/ai/negotiation", json=OFFER.model_dump(), headers=headers).status_code == 403
        assert client.post("/v1/ai/listing", json={"text": "Golf"}, headers=headers).status_code == 429
