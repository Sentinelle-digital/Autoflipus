import asyncio
import json
from datetime import timedelta

import httpx
import pytest
from fastapi.testclient import TestClient

from app.config import Settings
from app.core.firebase import SCOPE_FCM, FirebaseConfigError, FirebaseTokenProvider
from app.main import create_app
from app.models import Listing, utcnow
from app.services.alerts import AlertDeliveryError, AlertNotifier, AlertService, alert_rule_row, matches_alert
from app.storage.repository import Repository
from tests.helpers import QueueFetcher, make_settings


class RecordingNotifier:
    def __init__(self, *, fail_webhook: bool = False, fail_fcm: bool = False):
        self.webhooks: list[tuple[str, dict]] = []
        self.fcms: list[tuple[str, dict]] = []
        self.fail_webhook = fail_webhook
        self.fail_fcm = fail_fcm

    async def send_webhook(self, url: str, payload: dict) -> None:
        if self.fail_webhook:
            raise AlertDeliveryError("webhook HTTP 500")
        self.webhooks.append((url, payload))

    async def send_fcm(self, token: str, payload: dict) -> None:
        if self.fail_fcm:
            raise AlertDeliveryError("FCM HTTP 503")
        self.fcms.append((token, payload))


class FakeTokenProvider:
    def __init__(self, token: str = "fcm-access-token", project_id: str = "fcm-project"):
        self.token = token
        self.project_id = project_id
        self.calls = 0

    async def get_access_token(self) -> str:
        self.calls += 1
        return self.token


def test_alert_api_crud_validation_and_token_masking(tmp_path):
    settings = make_settings(tmp_path / "alerts-api.db", api_key="secret-key")
    app = create_app(settings, fetcher=QueueFetcher([]))
    headers = {"X-API-Key": "secret-key", "X-Admin-Token": "test-admin"}

    with TestClient(app) as client:
        assert client.get("/v1/alerts").status_code == 401

        base = {
            "name": "Audi pas cher",
            "query": "audi",
            "sources": ["2dehands.be", "vroom"],
            "countries": ["be"],
            "max_price": 20000,
            "webhook_url": "https://hooks.example/alert",
            "fcm_token": "secret-fcm-token-1234",
        }
        for invalid in (
            {**base, "name": "   "},
            {**base, "webhook_url": "ftp://hooks.example/alert"},
            {**base, "min_price": 30000, "max_price": 20000},
            {**base, "countries": ["BEL"]},
            {**base, "unknown_field": 1},
        ):
            assert client.post("/v1/alerts", json=invalid, headers=headers).status_code == 422
        unknown_source = client.post(
            "/v1/alerts",
            json={**base, "sources": ["unknown-source"]},
            headers=headers,
        )
        assert unknown_source.status_code == 422

        created = client.post("/v1/alerts", json=base, headers=headers)
        assert created.status_code == 201
        alert = created.json()
        alert_id = alert["id"]
        assert alert["sources"] == ["2dehands", "vroom"]
        assert alert["countries"] == ["BE"]
        assert alert["fcm_token_configured"] is True
        assert "fcm_token" not in alert
        assert alert["enabled"] is True
        assert alert["last_triggered_at"] is None

        listing = client.get("/v1/alerts", headers=headers).json()
        assert listing["total"] == 1
        assert listing["alerts"][0]["id"] == alert_id
        assert client.get(f"/v1/alerts/{alert_id}", headers=headers).json()["name"] == "Audi pas cher"
        assert client.get("/v1/alerts/999", headers=headers).status_code == 404

        patched = client.patch(
            f"/v1/alerts/{alert_id}",
            json={"name": "Audi max 15k", "max_price": 15000, "fcm_token": "", "enabled": False},
            headers=headers,
        )
        assert patched.status_code == 200
        patched_body = patched.json()
        assert patched_body["name"] == "Audi max 15k"
        assert patched_body["max_price"] == 15000.0
        assert patched_body["fcm_token_configured"] is False
        assert patched_body["enabled"] is False
        cleared = client.patch(f"/v1/alerts/{alert_id}", json={"max_price": None}, headers=headers)
        assert cleared.status_code == 200
        assert cleared.json()["max_price"] is None
        assert cleared.json()["min_price"] is None
        assert client.patch(f"/v1/alerts/{alert_id}", json={"name": None}, headers=headers).status_code == 422
        assert client.get("/v1/alerts", params={"enabled": "true"}, headers=headers).json()["total"] == 0
        assert client.get("/v1/alerts", params={"enabled": "false"}, headers=headers).json()["total"] == 1

        bad_patch = client.patch(
            f"/v1/alerts/{alert_id}",
            json={"min_price": 30000, "max_price": 10000},
            headers=headers,
        )
        assert bad_patch.status_code == 422
        assert client.patch("/v1/alerts/999", json={"name": "x"}, headers=headers).status_code == 404

        assert client.get(f"/v1/alerts/{alert_id}/events", headers=headers).json()["total"] == 0
        assert client.get("/v1/alert-events", headers=headers).json()["total"] == 0
        deleted = client.delete(f"/v1/alerts/{alert_id}", headers=headers)
        assert deleted.status_code == 204
        assert client.get(f"/v1/alerts/{alert_id}", headers=headers).status_code == 404
        assert client.delete(f"/v1/alerts/{alert_id}", headers=headers).status_code == 404


def test_scrape_triggers_webhook_fcm_and_stored_events_once(tmp_path, fixture_html):
    settings = make_settings(tmp_path / "alerts-scrape.db", api_key="secret-key")
    fetcher = QueueFetcher([fixture_html("classifieds.html"), fixture_html("classifieds.html")])
    notifier = RecordingNotifier()
    app = create_app(settings, fetcher=fetcher, alert_notifier=notifier)
    headers = {"X-API-Key": "secret-key", "X-Admin-Token": "test-admin"}

    with TestClient(app) as client:
        webhook_alert = client.post(
            "/v1/alerts",
            json={
                "name": "Ford BE",
                "query": "ford",
                "sources": ["2dehands"],
                "countries": ["BE"],
                "max_price": 5000,
                "webhook_url": "https://hooks.example/ford",
                "fcm_token": "fcm-token-ford",
            },
            headers=headers,
        ).json()
        stored_alert = client.post(
            "/v1/alerts",
            json={"name": "Renault", "query": "renault", "countries": ["BE"]},
            headers=headers,
        ).json()
        disabled_alert = client.post(
            "/v1/alerts",
            json={"name": "Désactivée", "query": "ford", "enabled": False},
            headers=headers,
        ).json()

        first = client.post(
            "/v1/scrape",
            json={"sources": ["2dehands"], "countries": ["BE"], "max_pages": 1},
            headers=headers,
        )
        assert first.status_code == 200
        assert first.json()["runs"][0]["status"] == "ok"
        assert first.json()["runs"][0]["listings_created"] == 2

        assert len(notifier.webhooks) == 1
        webhook_url, payload = notifier.webhooks[0]
        assert webhook_url == "https://hooks.example/ford"
        assert payload["event"] == "new_listing"
        assert payload["alert"] == {"id": webhook_alert["id"], "name": "Ford BE", "language": "fr"}
        assert payload["listing"]["sourceId"] == "m2478674161"
        assert payload["listing"]["price"] == 4600.0
        assert payload["listing"]["url"].startswith("https://www.2dehands.be/v/")
        assert payload["listing"]["images"]

        assert len(notifier.fcms) == 1
        fcm_token, fcm_payload = notifier.fcms[0]
        assert fcm_token == "fcm-token-ford"
        assert fcm_payload["alert"] == payload["alert"]
        assert fcm_payload["listing"]["title"].startswith("Ford Focus")

        events = client.get("/v1/alert-events", headers=headers).json()
        assert "image_url" in events["events"][0]
        assert events["total"] == 3
        by_alert = {}
        for event in events["events"]:
            by_alert.setdefault(event["alert_id"], []).append(event)
        ford_events = {event["channel"]: event for event in by_alert[webhook_alert["id"]]}
        assert ford_events["webhook"]["status"] == "sent"
        assert ford_events["fcm"]["status"] == "sent"
        assert ford_events["webhook"]["source_listing_id"] == "m2478674161"
        assert payload["eventId"] == ford_events["webhook"]["id"]
        assert fcm_payload["eventId"] == ford_events["fcm"]["id"]
        renault_events = by_alert[stored_alert["id"]]
        assert len(renault_events) == 1
        assert renault_events[0]["channel"] == "stored"
        assert renault_events[0]["status"] == "stored"
        assert renault_events[0]["source_listing_id"] == "m2478643671"
        assert disabled_alert["id"] not in by_alert

        ford = client.get(f"/v1/alerts/{webhook_alert['id']}", headers=headers).json()
        assert ford["last_triggered_at"] is not None
        assert client.get(f"/v1/alerts/{webhook_alert['id']}/events", headers=headers).json()["total"] == 2
        assert client.get("/v1/alert-events", params={"status": "failed"}, headers=headers).json()["total"] == 0

        second = client.post(
            "/v1/scrape",
            json={"sources": ["2dehands"], "countries": ["BE"], "max_pages": 1},
            headers=headers,
        )
        assert second.status_code == 200
        assert second.json()["runs"][0]["listings_updated"] == 2
        assert client.get("/v1/alert-events", headers=headers).json()["total"] == 3
        assert len(notifier.webhooks) == 1
        assert len(notifier.fcms) == 1

        assert client.delete(f"/v1/alerts/{stored_alert['id']}", headers=headers).status_code == 204
        assert client.get("/v1/alert-events", headers=headers).json()["total"] == 2


def test_webhook_fcm_http_payloads_and_partial_failure(tmp_path, fixture_html):
    requests: list[httpx.Request] = []

    def handler(request: httpx.Request) -> httpx.Response:
        requests.append(request)
        if request.url.host == "hooks.example":
            return httpx.Response(500, json={"error": "down"})
        assert request.headers["Authorization"] == "Bearer fcm-access-token"
        return httpx.Response(200, json={"name": "projects/fcm-project/messages/1"})

    async def run_app() -> None:
        settings = make_settings(tmp_path / "alerts-http.db", api_key="secret-key")
        client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
        notifier = AlertNotifier(
            settings,
            client=client,
            token_provider=FakeTokenProvider(),
        )
        app = create_app(
            settings,
            fetcher=QueueFetcher([fixture_html("classifieds.html")]),
            alert_notifier=notifier,
        )
        headers = {"X-API-Key": "secret-key", "X-Admin-Token": "test-admin"}
        with TestClient(app) as test_client:
            alert = test_client.post(
                "/v1/alerts",
                json={
                    "name": "Ford avec échec webhook",
                    "query": "ford",
                    "sources": ["2dehands.be"],
                    "webhook_url": "https://hooks.example/fail",
                    "fcm_token": "device-token-1",
                },
                headers=headers,
            )
            assert alert.status_code == 201
            alert_id = alert.json()["id"]
            scrape = test_client.post(
                "/v1/scrape",
                json={"sources": ["2dehands"], "max_pages": 1},
                headers=headers,
            )
            assert scrape.status_code == 200
            assert scrape.json()["runs"][0]["status"] == "ok"
            events = test_client.get(f"/v1/alerts/{alert_id}/events", headers=headers).json()["events"]
            by_channel = {event["channel"]: event for event in events}
            assert by_channel["webhook"]["status"] == "failed"
            assert by_channel["webhook"]["error"] == "webhook HTTP 500"
            assert by_channel["webhook"]["delivered_at"] is None
            assert by_channel["fcm"]["status"] == "sent"
            assert by_channel["fcm"]["error"] == ""
            assert by_channel["fcm"]["delivered_at"] is not None

        await client.aclose()

    asyncio.run(run_app())

    webhook_requests = [request for request in requests if request.url.host == "hooks.example"]
    assert len(webhook_requests) == 1
    webhook_body = json.loads(webhook_requests[0].content.decode("utf-8"))
    assert webhook_body["listing"]["sourceId"] == "m2478674161"
    fcm_requests = [request for request in requests if request.url.host == "fcm.googleapis.com"]
    assert len(fcm_requests) == 1
    fcm_request = fcm_requests[0]
    assert str(fcm_request.url) == "https://fcm.googleapis.com/v1/projects/fcm-project/messages:send"
    assert fcm_request.headers["Authorization"] == "Bearer fcm-access-token"
    fcm_body = json.loads(fcm_request.content.decode("utf-8"))
    assert fcm_body["message"]["token"] == "device-token-1"
    assert "Ford avec échec webhook" in fcm_body["message"]["notification"]["title"]
    assert fcm_body["message"]["data"]["sourceId"] == "m2478674161"
    assert fcm_body["message"]["data"]["alertId"]


def test_fcm_without_credentials_records_failure_without_breaking_scrape(tmp_path, fixture_html):
    settings = make_settings(tmp_path / "alerts-fcm-missing.db", api_key="secret-key")
    app = create_app(
        settings,
        fetcher=QueueFetcher([fixture_html("classifieds.html")]),
        alert_notifier=AlertNotifier(settings, client=httpx.AsyncClient(transport=httpx.MockTransport(
            lambda request: httpx.Response(200)
        ))),
    )
    headers = {"X-API-Key": "secret-key", "X-Admin-Token": "test-admin"}
    with TestClient(app) as client:
        alert = client.post(
            "/v1/alerts",
            json={
                "name": "Sans Firebase",
                "query": "renault",
                "fcm_token": "device-token-2",
            },
            headers=headers,
        ).json()
        scrape = client.post(
            "/v1/scrape",
            json={"sources": ["2dehands"], "max_pages": 1},
            headers=headers,
        )
        assert scrape.status_code == 200
        assert scrape.json()["runs"][0]["status"] == "ok"
        events = client.get(f"/v1/alerts/{alert['id']}/events", headers=headers).json()["events"]
        assert len(events) == 1
        assert events[0]["status"] == "failed"
        assert "Firebase credentials are not configured" in events[0]["error"]

    provider = FirebaseTokenProvider(scope=SCOPE_FCM, credentials_json="{not-json")
    with pytest.raises(FirebaseConfigError, match="invalid"):
        asyncio.run(provider.get_access_token())
    provider = FirebaseTokenProvider(scope=SCOPE_FCM, credentials_json='{"type": "wrong"}')
    with pytest.raises(FirebaseConfigError, match="invalid"):
        asyncio.run(provider.get_access_token())


def test_matches_alert_filters_and_missing_numeric_values():
    listing = {
        "source": "2dehands",
        "country": "BE",
        "title": "Ford Focus 1.0 Ecoboost",
        "brand": "Ford",
        "model": "Focus",
        "description": "Propre",
        "fuel": "Essence",
        "gearbox": "Manuelle",
        "body_type": "Break",
        "location": "Aalst",
        "price": 4600.0,
        "year": 2016,
        "mileage_km": 169628,
    }
    assert matches_alert(listing, {}) is True
    assert matches_alert(listing, {"sources": ["2dehands"], "countries": ["be"]}) is True
    assert matches_alert(listing, {"sources": ["vroom"]}) is False
    assert matches_alert(listing, {"countries": ["NL"]}) is False
    assert matches_alert(listing, {"brand": "ford", "fuel": "essence", "body_type": "break"}) is True
    assert matches_alert(listing, {"model": "Fiesta"}) is False
    assert matches_alert(listing, {"max_price": 5000, "min_year": 2015, "min_mileage_km": 100000}) is True
    assert matches_alert(listing, {"max_price": 4000}) is False
    assert matches_alert(listing, {"query": "focus propre"}) is True
    assert matches_alert(listing, {"query": "diesel"}) is False
    missing = {**listing, "price": None, "year": None, "mileage_km": None}
    assert matches_alert(missing, {"min_price": 1000}) is False
    assert matches_alert(missing, {"max_year": 2020}) is False
    assert matches_alert(missing, {"min_mileage_km": 1000}) is False


def test_updated_since_listing_filter_and_invalid_datetime(tmp_path):
    settings = make_settings(tmp_path / "updated-since.db")
    repository = Repository(settings.database_path)
    now = utcnow()
    for listing_id, minutes_ago in (("old", 120), ("recent", 5)):
        repository.upsert_listing(
            Listing(
                source="2dehands",
                source_listing_id=listing_id,
                country="BE",
                url=f"https://www.2dehands.be/v/{listing_id}",
                title=f"Voiture {listing_id}",
                price=10000.0,
                last_seen_at=now - timedelta(minutes=minutes_ago),
            )
        )
    cutoff = (now - timedelta(minutes=30)).isoformat(timespec="seconds")
    app = create_app(settings, fetcher=QueueFetcher([]), repository=repository)
    headers = {"X-API-Key": "test-secret", "X-Admin-Token": "test-admin"}
    with TestClient(app) as client:
        recent = client.get("/v1/listings", params={"updated_since": cutoff}, headers=headers)
        assert recent.status_code == 200
        assert [item["sourceId"] for item in recent.json()["items"]] == ["recent"]
        search = client.get(
            "/v1/listings/search",
            params={"q": "voiture", "updated_since": cutoff},
            headers=headers,
        )
        assert [item["sourceId"] for item in search.json()["items"]] == ["recent"]
        assert client.get("/v1/listings", params={"updated_since": "not-a-date"}, headers=headers).status_code == 422


def test_one_push_per_phone_when_several_searches_match(tmp_path):
    repository = Repository(tmp_path / "one-push.db")
    notifier = RecordingNotifier()
    service = AlertService(repository, make_settings(tmp_path / "one-push.db"), notifier=notifier)
    base = {"query": "volkswagen", "enabled": True}
    for name, token in (("VW", "phone-a"), ("VW golf", "phone-a"), ("VW ami", "phone-b")):
        repository.create_alert(alert_rule_row({**base, "name": name, "fcm_token": token}))
    listing = Listing(
        source="marktplaats", source_listing_id="1", url="https://x.example/1", title="Volkswagen Golf", country="NL"
    )

    events = asyncio.run(service.on_listing_created(listing))

    assert [token for token, _ in notifier.fcms] == ["phone-a", "phone-b"]
    # The second search keeps its own trace, without a second push.
    assert [(event["channel"], event["status"]) for event in events] == [
        ("fcm", "sent"),
        ("stored", "stored"),
        ("fcm", "sent"),
    ]


def test_second_search_retries_the_push_when_the_first_failed(tmp_path):
    class FailsOnce(RecordingNotifier):
        async def send_fcm(self, token: str, payload: dict) -> None:
            self.fail_fcm = not getattr(self, "tried", False)
            self.tried = True
            await super().send_fcm(token, payload)

    repository = Repository(tmp_path / "retry.db")
    notifier = FailsOnce()
    service = AlertService(repository, make_settings(tmp_path / "retry.db"), notifier=notifier)
    for name in ("VW", "VW golf"):
        repository.create_alert(alert_rule_row({"name": name, "query": "volkswagen", "fcm_token": "phone-a"}))
    listing = Listing(source="marktplaats", source_listing_id="1", url="https://x.example/1", title="Volkswagen Golf", country="NL")

    events = asyncio.run(service.on_listing_created(listing))

    assert [event["status"] for event in events] == ["failed", "sent"]


def test_push_follows_the_language_of_the_phone(tmp_path):
    repository = Repository(tmp_path / "language.db")
    dutch = repository.create_alert(alert_rule_row({"name": "Golf", "fcm_token": "a", "language": "nl"}))
    # A rule saved before the Dutch app has no language: it must load, and stay in French.
    repository.put_alert(99, {"name": "Golf", "query": "", "brand": "", "model": "", "fuel": "", "gearbox": "",
                              "body_type": "", "webhook_url": "", "fcm_token": "b", "enabled": True})
    titles = {}
    for alert_id in (dutch, 99):
        alert = repository.get_alert(alert_id)
        payload = {"alert": alert, "listing": {"title": "VW Golf"}}
        titles[alert_id] = AlertNotifier.fcm_message("t", payload)["message"]["notification"]
    assert titles[dutch] == {"title": "Nieuwe advertentie — Golf", "body": "VW Golf • Prijs te controleren"}
    assert titles[99] == {"title": "Nouvelle annonce — Golf", "body": "VW Golf • Prix à vérifier"}
    repository.close()
