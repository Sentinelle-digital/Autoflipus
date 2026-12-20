"""Matrice d'autorisation des écritures /v1/alerts (jeton Firebase + propriétaire).

Chaque cas paramétré est un scénario d'attaque ou de fonctionnement réel :
- POST /v1/alerts : jeton absent/invalide, compte Free, compte Pro, usurpation de userId.
- PATCH /v1/alerts/{id} : jeton, propriétaire, réattribution, mode legacy.
- DELETE /v1/alerts/{id} : jeton, propriétaire, règle sans propriétaire, ancien propriétaire downgradé, mode legacy.
"""

import pytest
from fastapi.testclient import TestClient

from app.core.firebase_auth import TokenVerificationError
from app.main import create_app
from app.models import AlertRuleCreate
from app.services.alerts import alert_rule_row
from tests.helpers import QueueFetcher, make_settings

HEADERS = {"X-API-Key": "test-secret"}
PRO_OWNER = "pro-owner"
PRO_OTHER = "pro-other"
FREE_USER = "free-user"
TOKENS = {
    "token-pro-owner": PRO_OWNER,
    "token-pro-other": PRO_OTHER,
    "token-free": FREE_USER,
}
BASE = {"name": "Audi pas cher", "query": "audi"}


class FakeVerifier:
    async def verify(self, token: str) -> str:
        if token not in TOKENS:
            raise TokenVerificationError("invalid token")
        return TOKENS[token]


class FakeEntitlements:
    def __init__(self, pro_users: set[str], enforcement: bool = True):
        self.pro_users = pro_users
        self.enforcement = enforcement
        self.calls: list[str] = []

    async def can_use_server_alerts(self, user_id: str) -> bool:
        self.calls.append(user_id)
        if not self.enforcement:
            return True
        return bool(user_id) and user_id in self.pro_users


def build_app(tmp_path, *, enforcement: bool = True, pro_users: set[str] | None = None):
    settings = make_settings(tmp_path / "matrix.db", plan_enforcement_enabled=enforcement)
    entitlements = FakeEntitlements(
        pro_users=pro_users if pro_users is not None else {PRO_OWNER, PRO_OTHER},
        enforcement=enforcement,
    )
    app = create_app(
        settings,
        fetcher=QueueFetcher([]),
        entitlements=entitlements,
        token_verifier=FakeVerifier(),
    )
    return app, entitlements


def auth_headers(token_kind: str) -> dict[str, str]:
    if token_kind == "none":
        return dict(HEADERS)
    if token_kind == "malformed":
        return {**HEADERS, "Authorization": "Bearer not-a-jwt"}
    if token_kind == "wrong-scheme":
        return {**HEADERS, "Authorization": "Basic token-pro-owner"}
    if token_kind == "bad":
        return {**HEADERS, "Authorization": "Bearer unknown-token"}
    return {**HEADERS, "Authorization": f"Bearer token-{token_kind}"}


TOKEN_UIDS = {
    "pro-owner": PRO_OWNER,
    "pro-other": PRO_OTHER,
    "free": FREE_USER,
}


@pytest.mark.parametrize(
    "token_kind",
    ["none", "malformed", "wrong-scheme", "bad", "free", "pro-owner", "pro-other"],
)
@pytest.mark.parametrize("body_user", ["omitted", "empty", "self", "other-pro"])
def test_post_alerts_authorization_matrix(tmp_path, token_kind, body_user):
    app, entitlements = build_app(tmp_path)
    token_uid = TOKEN_UIDS.get(token_kind)
    requested = ""
    if body_user == "self":
        requested = token_uid or FREE_USER
    elif body_user == "other-pro":
        requested = PRO_OTHER
    payload = dict(BASE)
    if body_user != "omitted":
        payload["user_id"] = requested

    with TestClient(app) as client:
        response = client.post("/v1/alerts", json=payload, headers=auth_headers(token_kind))
        if token_kind in {"none", "malformed", "wrong-scheme", "bad"}:
            assert response.status_code == 401
            assert response.json()["detail"] == "invalid_firebase_token" or response.json()[
                "detail"
            ].startswith("firebase_token_required")
            assert entitlements.calls == []
            return
        spoofed = bool(requested) and requested != token_uid
        if spoofed:
            assert response.status_code == 403
            assert "user_id_mismatch" in response.json()["detail"]
            assert entitlements.calls == []
            return
        if token_kind == "free":
            assert response.status_code == 403
            assert "plan_upgrade_required" in response.json()["detail"]
            assert entitlements.calls == [FREE_USER]
            return
        assert response.status_code == 201
        assert "user_id" not in response.json()
        stored = client.app.state.runtime.repository.get_alert(response.json()["id"])
        assert stored["user_id"] == token_uid
        assert entitlements.calls == [token_uid]


PATCH_BODIES = {
    "rename": {"name": "Audi 2"},
    "reassign-other": {"user_id": PRO_OTHER},
    "reassign-free": {"user_id": FREE_USER},
    "reassign-empty": {"user_id": ""},
    "clear-user-null": {"user_id": None},
    "reassign-self": {"user_id": PRO_OWNER},
}


@pytest.mark.parametrize("token_kind", ["none", "malformed", "wrong-scheme", "bad", "free", "pro-owner", "pro-other"])
@pytest.mark.parametrize("patch_kind", list(PATCH_BODIES))
def test_patch_alerts_authorization_matrix(tmp_path, token_kind, patch_kind):
    app, entitlements = build_app(tmp_path)
    body = PATCH_BODIES[patch_kind]
    with TestClient(app) as client:
        repo = client.app.state.runtime.repository
        alert_id = repo.create_alert(
            alert_rule_row(AlertRuleCreate(name="Audi", query="audi", user_id=PRO_OWNER).model_dump())
        )
        response = client.patch(f"/v1/alerts/{alert_id}", json=body, headers=auth_headers(token_kind))
        stored = repo.get_alert(alert_id)

        # A rule with an owner can never be reassigned, whatever the caller or mode.
        owner_change = patch_kind in {"reassign-other", "reassign-free", "reassign-empty", "clear-user-null"}
        if owner_change:
            assert response.status_code == 403
            assert "owner_change_forbidden" in response.json()["detail"]
            assert stored["user_id"] == PRO_OWNER
            assert entitlements.calls == []
            return

        if token_kind in {"none", "malformed", "wrong-scheme", "bad"}:
            assert response.status_code == 401
            assert entitlements.calls == []
            return
        if token_kind == "pro-other":
            assert response.status_code == 403
            assert "not_alert_owner" in response.json()["detail"]
            assert stored["name"] == "Audi"
            assert entitlements.calls == []
            return
        if token_kind == "free":
            # Ownership is checked before the plan: a Free account never owns a Pro rule here.
            assert response.status_code == 403
            assert "not_alert_owner" in response.json()["detail"]
            assert entitlements.calls == []
            return
        assert response.status_code == 200
        assert stored["user_id"] == PRO_OWNER
        if patch_kind == "rename":
            assert stored["name"] == "Audi 2"
        assert entitlements.calls == [PRO_OWNER]


@pytest.mark.parametrize("patch_kind", list(PATCH_BODIES))
def test_patch_alerts_legacy_mode_owner_rules(tmp_path, patch_kind):
    app, _ = build_app(tmp_path, enforcement=False)
    body = PATCH_BODIES[patch_kind]
    with TestClient(app) as client:
        repo = client.app.state.runtime.repository
        alert_id = repo.create_alert(
            alert_rule_row(AlertRuleCreate(name="Audi", query="audi", user_id=PRO_OWNER).model_dump())
        )
        response = client.patch(f"/v1/alerts/{alert_id}", json=body, headers=HEADERS)
        stored = repo.get_alert(alert_id)
        if patch_kind in {"reassign-other", "reassign-free", "reassign-empty", "clear-user-null"}:
            assert response.status_code == 403
            assert "owner_change_forbidden" in response.json()["detail"]
            assert stored["user_id"] == PRO_OWNER
        else:
            assert response.status_code == 200
            assert stored["user_id"] == PRO_OWNER


@pytest.mark.parametrize("token_kind", ["none", "bad", "free", "pro-owner", "pro-other"])
def test_legacy_unowned_rule_claiming_matrix(tmp_path, token_kind):
    app, entitlements = build_app(tmp_path)
    with TestClient(app) as client:
        repo = client.app.state.runtime.repository
        alert_id = repo.create_alert(alert_rule_row(AlertRuleCreate(name="Legacy", query="audi").model_dump()))
        response = client.patch(f"/v1/alerts/{alert_id}", json={"name": "Legacy 2"}, headers=auth_headers(token_kind))
        stored = repo.get_alert(alert_id)
        if token_kind in {"none", "bad"}:
            assert response.status_code == 401
            assert stored["user_id"] == ""
        elif token_kind == "free":
            assert response.status_code == 403
            assert "plan_upgrade_required" in response.json()["detail"]
            assert stored["user_id"] == ""
            assert entitlements.calls == [FREE_USER]
        else:
            expected_uid = TOKEN_UIDS[token_kind]
            assert response.status_code == 200
            assert stored["user_id"] == expected_uid
            assert stored["name"] == "Legacy 2"
            assert entitlements.calls == [expected_uid]


@pytest.mark.parametrize(
    "token_kind",
    ["none", "malformed", "wrong-scheme", "bad", "free", "pro-other", "pro-owner"],
)
def test_delete_alerts_authorization_matrix(tmp_path, token_kind):
    app, entitlements = build_app(tmp_path)
    with TestClient(app) as client:
        repo = client.app.state.runtime.repository
        alert_id = repo.create_alert(
            alert_rule_row(AlertRuleCreate(name="Audi", query="audi", user_id=PRO_OWNER).model_dump())
        )
        response = client.delete(f"/v1/alerts/{alert_id}", headers=auth_headers(token_kind))
        if token_kind == "pro-owner":
            assert response.status_code == 204
            assert repo.get_alert(alert_id) is None
            # Deletion is not a plan feature: no entitlement lookup and no plan block.
            assert entitlements.calls == []
        elif token_kind in {"none", "malformed", "wrong-scheme", "bad"}:
            assert response.status_code == 401
            assert repo.get_alert(alert_id) is not None
        else:
            # Valid token but the rule belongs to PRO_OWNER: never deleted.
            assert response.status_code == 403
            assert "not_alert_owner" in response.json()["detail"]
            assert repo.get_alert(alert_id) is not None
            assert entitlements.calls == []


def test_delete_alert_owner_can_delete_after_downgrade(tmp_path):
    # A downgraded owner keeps the right to delete their own rule; dispatch already ignores it.
    app, entitlements = build_app(tmp_path, pro_users=set())
    with TestClient(app) as client:
        repo = client.app.state.runtime.repository
        alert_id = repo.create_alert(
            alert_rule_row(AlertRuleCreate(name="Audi", query="audi", user_id=PRO_OWNER).model_dump())
        )
        response = client.delete(f"/v1/alerts/{alert_id}", headers=auth_headers("pro-owner"))
        assert response.status_code == 204
        assert repo.get_alert(alert_id) is None
        assert entitlements.calls == []


@pytest.mark.parametrize(
    ("token_kind", "expected"),
    [("none", 401), ("bad", 401), ("pro-owner", 404)],
)
def test_delete_alert_unknown_id_still_authenticates_first(tmp_path, token_kind, expected):
    app, _ = build_app(tmp_path)
    with TestClient(app) as client:
        response = client.delete("/v1/alerts/9999", headers=auth_headers(token_kind))
        assert response.status_code == expected


def test_delete_unowned_legacy_rule_forbidden_under_enforcement(tmp_path):
    # A rule with no verified owner cannot be deleted (nor claimed) through the API.
    app, entitlements = build_app(tmp_path)
    with TestClient(app) as client:
        repo = client.app.state.runtime.repository
        alert_id = repo.create_alert(alert_rule_row(AlertRuleCreate(name="Legacy", query="audi").model_dump()))
        response = client.delete(f"/v1/alerts/{alert_id}", headers=auth_headers("pro-owner"))
        assert response.status_code == 403
        assert "not_alert_owner" in response.json()["detail"]
        assert repo.get_alert(alert_id) is not None
        assert entitlements.calls == []


@pytest.mark.parametrize("with_token", [False, True])
def test_delete_alert_legacy_mode_keeps_api_key_only(tmp_path, with_token):
    # Enforcement disabled = explicit legacy/dev mode: DELETE stays API-key only.
    app, _ = build_app(tmp_path, enforcement=False)
    with TestClient(app) as client:
        repo = client.app.state.runtime.repository
        alert_id = repo.create_alert(
            alert_rule_row(AlertRuleCreate(name="Audi", query="audi", user_id=PRO_OWNER).model_dump())
        )
        headers = auth_headers("pro-owner") if with_token else HEADERS
        assert client.delete(f"/v1/alerts/{alert_id}", headers=headers).status_code == 204
        assert repo.get_alert(alert_id) is None
        assert client.delete("/v1/alerts/9999", headers=HEADERS).status_code == 404
