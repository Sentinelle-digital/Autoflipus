"""Checks "Tout déconnecter" and "Supprimer mon compte" on the live server, with a throwaway account made for the run.

Only ever touches the account it creates (random uid, no email, no password), with a Pro subscription
in Stripe's test mode: no real money. Started by the
"Check account deletion" workflow, whose logs are public: never print a token, a uid or an answer body.
"""

from __future__ import annotations

import json
import os
import secrets
import sys
import time
from typing import Any

import httpx
from google.auth import crypt, jwt
from google.auth.transport.requests import Request
from google.oauth2 import service_account

SERVER = "https://flipus-alertes.fly.dev"
IDENTITY = "https://identitytoolkit.googleapis.com/v1"
FIRESTORE = "https://firestore.googleapis.com/v1"
STRIPE = "https://api.stripe.com/v1"
# Same price as OFFERS in app/services/billing.py.
PRO_PRICE = "flipus_pro_monthly_1999"
CUSTOM_TOKEN_AUDIENCE = (
    "https://identitytoolkit.googleapis.com/google.identity.identitytoolkit.v1.IdentityToolkit"
)


class CheckFailed(RuntimeError):
    pass


def expect(response: httpx.Response, step: str, *statuses: int) -> dict[str, Any]:
    if response.status_code not in statuses:
        raise CheckFailed(f"{step}: HTTP {response.status_code}")
    return response.json() if response.content else {}


class LiveCheck:
    def __init__(self, client: httpx.Client, credentials_info: dict[str, Any], web_key: str, server_key: str,
                 stripe_key: str):
        credentials = service_account.Credentials.from_service_account_info(
            credentials_info, scopes=["https://www.googleapis.com/auth/cloud-platform"]
        )
        credentials.refresh(Request())
        project = credentials_info["project_id"]
        self.client = client
        self.info = credentials_info
        self.web_key = web_key
        self.server_key = server_key
        self.stripe = {"Authorization": f"Bearer {stripe_key}"}
        self.customer = ""
        self.subscription = ""
        self.payment_page = ""
        self.admin = {"Authorization": f"Bearer {credentials.token}"}
        self.accounts = f"{IDENTITY}/projects/{project}/accounts"
        self.documents = f"{FIRESTORE}/projects/{project}/databases/(default)/documents"
        self.uid = f"flipus-check-{secrets.token_hex(12)}"
        self.paths = [f"users/{self.uid}"] + [
            f"users/{self.uid}/{path}" for path in ("vehicles/check", "expenses/check", "entitlements/current")
        ] + [f"proReservations/{self.uid}"]

    def sign_in(self) -> str:
        """Creates the account and returns its ID token, as the app would send it."""
        now = int(time.time())
        email = self.info["client_email"]
        claims = {
            "iss": email, "sub": email, "aud": CUSTOM_TOKEN_AUDIENCE,
            "iat": now, "exp": now + 600, "uid": self.uid,
        }
        custom = jwt.encode(crypt.RSASigner.from_service_account_info(self.info), claims).decode()
        response = self.client.post(
            f"{IDENTITY}/accounts:signInWithCustomToken",
            params={"key": self.web_key},
            json={"token": custom, "returnSecureToken": True},
        )
        signed_in = expect(response, "create the throwaway account", 200)
        self.refresh_token = signed_in["refreshToken"]
        return signed_in["idToken"]

    def can_stay_signed_in(self) -> bool:
        """What a phone does every hour to stay connected."""
        response = self.client.post(
            "https://securetoken.googleapis.com/v1/token",
            params={"key": self.web_key},
            data={"grant_type": "refresh_token", "refresh_token": self.refresh_token},
        )
        expect(response, "renew the sign-in", 200, 400)
        return response.status_code == 200

    def account_exists(self) -> bool:
        response = self.client.post(f"{self.accounts}:lookup", headers=self.admin, json={"localId": [self.uid]})
        return bool(expect(response, "look the account up", 200).get("users"))

    def document_exists(self, path: str) -> bool:
        response = self.client.get(f"{self.documents}/{path}", headers=self.admin)
        expect(response, "read a document", 200, 404)
        return response.status_code == 200

    def stripe_call(self, method: str, path: str, step: str, data: dict[str, str] | None = None) -> dict[str, Any]:
        return expect(self.client.request(method, f"{STRIPE}{path}", headers=self.stripe, data=data), step, 200)

    def subscribe(self) -> None:
        """A running Pro subscription paid with Stripe's test card, and a payment page left open."""
        tags = {"metadata[app]": "flipus", "metadata[firebase_uid]": self.uid}
        prices = self.stripe_call("GET", f"/prices?active=true&lookup_keys[]={PRO_PRICE}", "find the Pro price")
        if not prices["data"]:
            raise CheckFailed("the Pro price does not exist yet in Stripe's test mode")
        item = {"price": prices["data"][0]["id"]}
        self.customer = self.stripe_call("POST", "/customers", "create the customer", tags)["id"]
        card = self.stripe_call(
            "POST", "/payment_methods/pm_card_visa/attach", "attach the test card", {"customer": self.customer}
        )
        subscription = self.stripe_call("POST", "/subscriptions", "subscribe", {
            **tags, "metadata[plan]": "PRO", "customer": self.customer,
            "items[0][price]": item["price"], "default_payment_method": card["id"],
        })
        if subscription["livemode"] or subscription["status"] != "active":
            raise CheckFailed("the test subscription is not running, nothing was tested")
        self.subscription = subscription["id"]
        self.payment_page = self.stripe_call("POST", "/checkout/sessions", "open a payment page", {
            "customer": self.customer, "mode": "subscription", "success_url": SERVER,
            "line_items[0][price]": item["price"], "line_items[0][quantity]": "1",
        })["id"]

    def run(self) -> None:
        user = {"X-API-Key": self.server_key, "Authorization": f"Bearer {self.sign_in()}"}
        self.subscribe()
        for path in self.paths:
            # Pro, because alerts on the server are a Pro feature. Same fields as a real purchase.
            body = {"fields": {
                "plan": {"stringValue": "PRO"},
                "billingProvider": {"stringValue": "stripe"},
                "stripeTestCustomerId": {"stringValue": self.customer},
            }}
            response = self.client.patch(f"{self.documents}/{path}", headers=self.admin, json=body)
            expect(response, "write a document", 200)
        # Switched off: it must not start a scan of the real sites.
        rule = {"name": "check", "query": "check", "enabled": False}
        response = self.client.post(f"{SERVER}/v1/alerts", headers=user, json=rule)
        self.paths.append(f"server_alert_rules/{expect(response, 'create an alert', 201)['id']}")
        if not self.account_exists() or not all(self.document_exists(path) for path in self.paths):
            raise CheckFailed("the throwaway account is not complete, nothing was tested")
        print(f"Throwaway account ready: sign-in, {len(self.paths) - 1} documents, 1 alert, 1 test subscription")

        if not self.can_stay_signed_in():
            raise CheckFailed("the sign-in cannot be renewed, so signing out was not tested")
        time.sleep(2)  # Sessions opened in the same second as the call stay valid.
        response = self.client.post(f"{SERVER}/v1/account/sign-out-everywhere", headers=user)
        expect(response, "sign out everywhere", 204)
        if self.can_stay_signed_in():
            raise CheckFailed("a device is still signed in after signing out everywhere")
        print("Signed out everywhere: the sign-in can no longer be renewed")

        expect(self.client.delete(f"{SERVER}/v1/account", headers=user), "delete the account", 204)
        subscription = self.stripe_call("GET", f"/subscriptions/{self.subscription}", "read the subscription")
        if subscription["status"] != "canceled":
            raise CheckFailed(f"the subscription is still {subscription['status']} after the deletion")
        page = self.stripe_call("GET", f"/checkout/sessions/{self.payment_page}", "read the payment page")
        if page["status"] != "expired":
            raise CheckFailed(f"the payment page is still {page['status']} after the deletion")
        print("Subscription cancelled and payment page closed")
        time.sleep(15)  # Stripe now tells the server about the cancellation: it must not write the plan back.
        left = [path.split("/")[-2] for path in self.paths if self.document_exists(path)]
        if self.account_exists():
            left.append("sign-in")
        if left:
            raise CheckFailed(f"still there after the deletion: {', '.join(left)}")
        print("Deleted by the live server: sign-in, documents and alert are all gone")

    def clean_up(self) -> None:
        """Leaves nothing behind when the check stops halfway."""
        if self.customer:
            self.client.delete(f"{STRIPE}/customers/{self.customer}", headers=self.stripe)
        for path in self.paths:
            self.client.delete(f"{self.documents}/{path}", headers=self.admin)
        if self.account_exists():
            self.client.post(f"{self.accounts}:delete", headers=self.admin, json={"localId": self.uid})


def main() -> int:
    stripe_key = os.environ["STRIPE_SECRET_KEY"].strip()
    if not stripe_key.startswith(("sk_test_", "rk_test_")):
        print("::error::STRIPE_SECRET_KEY is not a test key")
        return 1
    google_services = json.loads(os.environ["GOOGLE_SERVICES_JSON"])
    with httpx.Client(timeout=60.0) as client:
        check = LiveCheck(
            client,
            json.loads(os.environ["AUTOFLIP_FIREBASE_CREDENTIALS_JSON"]),
            google_services["client"][0]["api_key"][0]["current_key"],
            os.environ["AUTOFLIP_API_KEY"].strip(),
            stripe_key,
        )
        try:
            check.run()
        except CheckFailed as exc:
            print(f"::error::{exc}")
            return 1
        finally:
            check.clean_up()
    return 0


if __name__ == "__main__":
    sys.exit(main())
