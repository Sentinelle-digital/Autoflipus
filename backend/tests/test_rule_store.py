import json
import time

import httpx
from fastapi.testclient import TestClient

from app.main import create_app
from app.services.rule_store import FirestoreRuleStore
from app.storage.repository import Repository
from tests.helpers import QueueFetcher, make_settings

HEADERS = {"X-API-Key": "test-secret"}


class TokenProvider:
    project_id = "demo"

    async def get_access_token(self):
        return "token"


class FakeFirestore:
    def __init__(self):
        self.documents = {}
        self.down = False

    def __call__(self, request: httpx.Request) -> httpx.Response:
        assert "/documents/server_alert_rules" in request.url.path
        if self.down:
            return httpx.Response(503)
        name = request.url.path.rsplit("/", 1)[1]
        if request.method == "GET":
            names = sorted(self.documents)
            start = int(request.url.params.get("pageToken", 0))
            page = {"documents": [self.documents[key] for key in names[start : start + 1]]}
            if start + 1 < len(names):
                page["nextPageToken"] = str(start + 1)
            return httpx.Response(200, json=page)
        if request.method == "PATCH":
            self.documents[name] = json.loads(request.content)
        else:
            self.documents.pop(name, None)
        return httpx.Response(200, json={})


def make_client(tmp_path, name, firestore):
    settings = make_settings(tmp_path / name)
    repository = Repository(settings.database_path)
    store = FirestoreRuleStore(
        settings,
        repository,
        client=httpx.AsyncClient(transport=httpx.MockTransport(firestore)),
        token_provider=TokenProvider(),
    )
    return TestClient(create_app(settings, fetcher=QueueFetcher([]), repository=repository, rule_store=store))


def wait_ready(client):
    for _ in range(100):
        if client.get("/health").json()["alert_rules"] == "ready":
            return
        time.sleep(0.02)
    raise AssertionError("rules never became ready")


def test_rules_survive_a_restart_with_an_empty_disk(tmp_path):
    firestore = FakeFirestore()
    with make_client(tmp_path, "one.db", firestore) as client:
        wait_ready(client)
        created = [
            client.post("/v1/alerts", json={"name": name, "query": name, "fcm_token": "phone"}, headers=HEADERS).json()
            for name in ("golf", "audi", "bmw")
        ]
        assert client.patch(f"/v1/alerts/{created[0]['id']}", json={"max_price": 9000}, headers=HEADERS).status_code == 200
        assert client.delete(f"/v1/alerts/{created[1]['id']}", headers=HEADERS).status_code == 204

    with make_client(tmp_path, "two.db", firestore) as client:
        wait_ready(client)
        rules = {item["name"]: item for item in client.get("/v1/alerts", headers=HEADERS).json()["alerts"]}
        assert set(rules) == {"golf", "bmw"}
        assert rules["golf"]["id"] == created[0]["id"]
        assert rules["golf"]["max_price"] == 9000
        assert rules["golf"]["fcm_token_configured"] is True


def test_firestore_outage_never_answers_not_found_or_keeps_a_half_saved_rule(tmp_path):
    firestore = FakeFirestore()
    firestore.down = True
    with make_client(tmp_path, "down.db", firestore) as client:
        assert client.get("/health").json()["alert_rules"] == "loading"
        assert client.patch("/v1/alerts/5", json={"name": "x"}, headers=HEADERS).status_code == 503

    firestore.down = False
    with make_client(tmp_path, "up.db", firestore) as client:
        wait_ready(client)
        firestore.down = True
        assert client.post("/v1/alerts", json={"name": "golf"}, headers=HEADERS).status_code == 503
        assert client.get("/v1/alerts", headers=HEADERS).json()["total"] == 0
