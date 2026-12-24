import re

import pytest
from fastapi.testclient import TestClient

from app.services.alerts import AlertNotifier, alert_rule_row
from app.services.mailer import MailError
from app.services.sales import SalesDesk
from tests.test_billing import HEADERS, LIVE, UID, Shop

ANSWERS = {"name": "Jean <b>Dupont</b>", "contract": "jean@example.org", "email": "jean@example.org"}


class Outbox:
    configured = True

    def __init__(self):
        self.sent: list[tuple[str, str, str]] = []
        self.down = False

    async def send(self, to: str, subject: str, text: str) -> None:
        if self.down:
            raise MailError("down")
        self.sent.append((to, subject, text))


class Phones:
    def __init__(self):
        self.sent: list[tuple[str, dict]] = []

    async def send_fcm(self, token: str, payload: dict) -> None:
        self.sent.append((token, AlertNotifier.fcm_message(token, payload)["message"]))


@pytest.fixture
def world(tmp_path):
    return lambda **settings: World(tmp_path, **settings)


class World:
    def __init__(self, tmp_path, **settings):
        self.shop = Shop(tmp_path, **settings)
        self.mail, self.phones = Outbox(), Phones()
        self.documents = self.shop.firestore.documents

    def __enter__(self):
        self._client = TestClient(self.shop.app)
        client = self._client.__enter__()
        runtime = self.shop.app.state.runtime
        self.repository = runtime.repository
        self.desk = runtime.sales = SalesDesk(
            self.shop.settings,
            runtime.repository,
            self.shop.entitlements,
            self.shop.billing,
            self.shop.free_days,
            self.phones,
            self.mail,
        )
        for uid, token in (("boss", "boss-phone"), (UID, "phone")):
            rule = {"name": "Golf", "query": "golf", "fcm_token": token, "user_id": uid}
            runtime.repository.create_alert(alert_rule_row(rule))
        self.documents["serverConfig/owner"] = {"uids": {"stringValue": "boss"}}
        return client

    def __exit__(self, *error):
        self._client.__exit__(*error)


def test_reserving_pro_is_noted_once_and_tells_the_owner(world):
    here = world()
    with here as client:
        stranger = {**HEADERS, "Authorization": "Bearer stranger"}
        assert client.get("/v1/billing/status", headers=stranger).json() == {"open": False, "reserved": False}
        for _ in range(2):
            assert client.post("/v1/billing/reservation", headers=stranger).json() == {"reserved": True}
        assert client.get("/v1/billing/status", headers=stranger).json() == {"open": False, "reserved": True}
        assert client.get("/v1/billing/status", headers=HEADERS).json()["open"] is True
        assert client.post("/v1/billing/reservation", headers={"X-API-Key": "test-secret"}).status_code == 401
        assert [token for token, _ in here.phones.sent] == ["boss-phone"]
        assert here.phones.sent[0][1]["notification"]["title"] == "Nouvelle réservation Pro"
    assert here.shop.stripe.calls == []


def test_people_who_reserved_are_told_once_when_sales_open(world):
    here = world(**LIVE)
    with here as client:
        here.documents[f"proReservations/{UID}"] = {}
        here.documents["proReservations/told"] = {"toldAt": {"timestampValue": "x"}}
        assert client.portal.call(here.desk.announce_opening) == 1
        assert client.portal.call(here.desk.announce_opening) == 0
    assert [to for to, _, _ in here.mail.sent] == [f"{UID}@example.org"]
    assert [token for token, _ in here.phones.sent] == ["phone"]


def test_nobody_is_told_while_sales_are_closed(world):
    here = world()
    with here as client:
        here.documents[f"proReservations/{UID}"] = {}
        assert client.portal.call(here.desk.announce_opening) == 0
    assert here.mail.sent == []


def test_withdrawal_in_two_steps_with_an_acknowledgement(world):
    here = world(**LIVE)
    with here as client:
        assert "Renoncer au contrat ici" in client.get("/retractation").text
        asked = client.post("/retractation", data=ANSWERS)
        assert "Confirmer la rétractation" in asked.text and "<b>Dupont" not in asked.text
        assert not any(name.startswith("withdrawals/") for name in here.documents)

        done = client.post("/retractation", data={**ANSWERS, "confirm": "yes"})
        reference = re.search(r"<strong>(\w+)</strong>", done.text)[1]
        assert here.documents[f"withdrawals/{reference}"]["email"]["stringValue"] == "jean@example.org"
        (to, _, text), (owner, _, _) = here.mail.sent
        assert (to, owner) == ("jean@example.org", "contact@example.org")
        assert reference in text and re.search(r"Reçue le : \d\d/\d\d/\d{4} à \d\d:\d\d:\d\d", text)

        # The declaration counts even when the e-mail fails, and the page says so.
        here.mail.down = True
        assert "aura du retard" in client.post("/retractation", data={**ANSWERS, "confirm": "yes"}).text
        here.shop.firestore.down = True
        assert client.post("/retractation", data={**ANSWERS, "confirm": "yes"}).status_code == 503
        assert client.post("/retractation", data={**ANSWERS, "confirm": "yes"}).status_code == 429


@pytest.mark.parametrize(
    "wrong", [{"name": " "}, {"contract": ""}, {"email": "jean"}, {"email": "a@b.be, c@d.be"}]
)
def test_incomplete_withdrawals_are_sent_back(world, wrong):
    here = world()
    with here as client:
        assert client.post("/retractation", data={**ANSWERS, **wrong, "confirm": "yes"}).status_code == 422
        assert client.post("/retractation", content=b"x" * 10_001).status_code == 413
    assert here.mail.sent == []


def test_sales_terms_show_the_seller_and_say_when_they_are_a_draft(world):
    with world() as client:
        assert "Projet de conditions" in client.get("/conditions-de-vente").text


def test_sales_terms_once_open(world):
    with world(**LIVE) as client:
        page = client.get("/conditions-de-vente").text
        assert "Projet de conditions" not in page
        assert "BCE 0123.456.749" in page and "19,99 € par mois" in page
