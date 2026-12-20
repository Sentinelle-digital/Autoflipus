import asyncio
import base64
import json
import time

import httpx
import pytest
import rsa

from app.core.firebase_auth import FirebaseTokenVerifier, TokenVerificationError, TokenVerificationUnavailable

_KEYS = rsa.newkeys(2048)
_PRIVATE = _KEYS[1]
_OTHER_PRIVATE = rsa.newkeys(2048)[1]
KID = "kid-1"
OTHER_KID = "kid-2"
PROJECT = "demo-project"
CLOCK = 1_000_000.0


def _b64(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode("ascii")


def _jwk(private_key: rsa.PrivateKey, kid: str) -> dict:
    public = rsa.PublicKey(private_key.n, private_key.e)
    return {
        "kty": "RSA",
        "alg": "RS256",
        "use": "sig",
        "kid": kid,
        "n": _b64(public.n.to_bytes((public.n.bit_length() + 7) // 8, "big")),
        "e": _b64(public.e.to_bytes((public.e.bit_length() + 7) // 8, "big")),
    }


def make_token(
    *,
    kid: str | None = KID,
    alg: str = "RS256",
    private_key: rsa.PrivateKey | None = _PRIVATE,
    claims: dict | None = None,
    drop: tuple[str, ...] = (),
    header_extra: dict | None = None,
    now: float = CLOCK,
) -> str:
    now_int = int(now)
    payload = {
        "aud": PROJECT,
        "iss": f"https://securetoken.google.com/{PROJECT}",
        "sub": "user-1",
        "iat": now_int - 60,
        "exp": now_int + 3600,
        "auth_time": now_int - 60,
    }
    if claims:
        payload.update(claims)
    for key in drop:
        payload.pop(key, None)
    header: dict = {"alg": alg, "typ": "JWT"}
    if kid is not None:
        header["kid"] = kid
    if header_extra:
        header.update(header_extra)
    head = _b64(json.dumps(header, separators=(",", ":")).encode("utf-8"))
    body = _b64(json.dumps(payload, separators=(",", ":")).encode("utf-8"))
    signing_input = f"{head}.{body}".encode("ascii")
    if alg == "RS256" and private_key is not None:
        signature = rsa.sign(signing_input, private_key, "SHA-256")
    else:
        signature = b"x" * 256
    return f"{head}.{body}.{_b64(signature)}"


class JWKSState:
    def __init__(self, *, fmt: str = "list", max_age: int = 3600):
        self.calls = 0
        self.keys = {KID: _PRIVATE}
        self.fmt = fmt
        self.status = 200
        self.max_age = max_age
        self.payload_override = None

    def handler(self, request: httpx.Request) -> httpx.Response:
        self.calls += 1
        if self.status != 200:
            return httpx.Response(self.status, json={})
        if self.payload_override is not None:
            return httpx.Response(200, json=self.payload_override)
        if self.fmt == "dict":
            keys = {
                kid: {k: v for k, v in _jwk(key, kid).items() if k != "kid"}
                for kid, key in self.keys.items()
            }
            payload = {"keys": keys}
        else:
            payload = {"keys": [_jwk(key, kid) for kid, key in self.keys.items()]}
        return httpx.Response(
            200,
            json=payload,
            headers={"Cache-Control": f"public, max-age={self.max_age}"},
        )


def make_verifier(state: JWKSState, *, project: str = PROJECT, clock=None):
    clock = clock or (lambda: CLOCK)
    client = httpx.AsyncClient(transport=httpx.MockTransport(state.handler))
    verifier = FirebaseTokenVerifier(project, client=client, jwks_url="https://jwks.test/keys", clock=clock)
    return verifier, client


@pytest.mark.parametrize("fmt", ["list", "dict"])
def test_valid_token_returns_uid_and_caches_jwks(fmt):
    async def scenario():
        state = JWKSState(fmt=fmt)
        verifier, client = make_verifier(state)
        assert await verifier.verify(make_token()) == "user-1"
        assert await verifier.verify(make_token(claims={"sub": "user-2"})) == "user-2"
        assert state.calls == 1
        await client.aclose()

    asyncio.run(scenario())


def test_unknown_kid_refreshes_keys_and_cache_expires():
    async def scenario():
        now = [CLOCK]
        state = JWKSState(max_age=120)
        verifier, client = make_verifier(state, clock=lambda: now[0])
        assert await verifier.verify(make_token()) == "user-1"
        assert state.calls == 1

        # A forced reload is throttled for 30 s to avoid JWKS fetch amplification.
        now[0] += 31
        state.keys = {OTHER_KID: _PRIVATE}
        assert await verifier.verify(make_token(kid=OTHER_KID)) == "user-1"
        assert state.calls == 2

        # Old or random kids within the throttle window do not trigger new fetches.
        with pytest.raises(TokenVerificationError):
            await verifier.verify(make_token(kid=KID))
        with pytest.raises(TokenVerificationError):
            await verifier.verify(make_token(kid="random-kid"))
        assert state.calls == 2

        now[0] += 121
        state.keys = {KID: _PRIVATE}
        assert await verifier.verify(make_token()) == "user-1"
        assert state.calls == 3
        await client.aclose()

    asyncio.run(scenario())


@pytest.mark.parametrize(
    "kwargs",
    [
        {"claims": {"exp": int(CLOCK) - 1}},
        {"claims": {"exp": "9999999999"}},
        {"claims": {"exp": True}},
        {"drop": ("exp",)},
        {"claims": {"aud": "other-project"}},
        {"drop": ("aud",)},
        {"claims": {"iss": "https://securetoken.google.com/other-project"}},
        {"drop": ("iss",)},
        {"claims": {"iat": int(CLOCK) + 600}},
        {"drop": ("iat",)},
        {"claims": {"auth_time": int(CLOCK) + 600}},
        {"claims": {"auth_time": "yesterday"}},
        {"claims": {"sub": ""}},
        {"drop": ("sub",)},
        {"claims": {"sub": "bad/uid"}},
        {"claims": {"sub": "bad uid"}},
        {"claims": {"sub": "x" * 129}},
    ],
)
def test_invalid_claims_are_rejected(kwargs):
    async def scenario():
        state = JWKSState()
        verifier, client = make_verifier(state)
        with pytest.raises(TokenVerificationError):
            await verifier.verify(make_token(**kwargs))
        await client.aclose()

    asyncio.run(scenario())


@pytest.mark.parametrize(
    "kwargs",
    [
        {"alg": "none", "private_key": None},
        {"alg": "HS256", "private_key": None},
        {"kid": None},
        {"kid": "unknown-kid"},
        {"private_key": _OTHER_PRIVATE},
    ],
)
def test_invalid_signature_or_header_are_rejected(kwargs):
    async def scenario():
        state = JWKSState()
        verifier, client = make_verifier(state)
        with pytest.raises(TokenVerificationError):
            await verifier.verify(make_token(**kwargs))
        await client.aclose()

    asyncio.run(scenario())


@pytest.mark.parametrize("token", ["", "abc", "a.b", "a.b.c.d", "....", "eyJhbGciOiJSUzI1NiJ9.bm90LWpzb24.sig"])
def test_malformed_tokens_are_rejected(token):
    async def scenario():
        state = JWKSState()
        verifier, client = make_verifier(state)
        with pytest.raises(TokenVerificationError):
            await verifier.verify(token)
        assert state.calls == 0
        await client.aclose()

    asyncio.run(scenario())


def test_missing_project_id_is_rejected_before_network():
    async def scenario():
        state = JWKSState()
        verifier, client = make_verifier(state, project="")
        with pytest.raises(TokenVerificationError):
            await verifier.verify(make_token())
        assert state.calls == 0
        await client.aclose()

    asyncio.run(scenario())


def test_jwks_outages_are_reported_as_unavailable():
    # Google JWKS outages are infrastructure errors (mapped to HTTP 503), not invalid tokens (401).
    async def scenario():
        state = JWKSState()
        state.status = 500
        verifier, client = make_verifier(state)
        with pytest.raises(TokenVerificationUnavailable):
            await verifier.verify(make_token())
        await client.aclose()

        state.payload_override = {"keys": []}
        verifier, client = make_verifier(state)
        with pytest.raises(TokenVerificationUnavailable):
            await verifier.verify(make_token())
        await client.aclose()

        def failing(_request: httpx.Request) -> httpx.Response:
            raise httpx.ConnectError("offline")

        client = httpx.AsyncClient(transport=httpx.MockTransport(failing))
        verifier = FirebaseTokenVerifier(PROJECT, client=client, jwks_url="https://jwks.test/keys", clock=lambda: CLOCK)
        with pytest.raises(TokenVerificationUnavailable):
            await verifier.verify(make_token())
        await client.aclose()

    asyncio.run(scenario())


def test_b64url_helper_rejects_bad_payloads():
    # A payload that is valid base64url but not a JSON object is rejected.
    now = int(CLOCK)
    head = _b64(json.dumps({"alg": "RS256", "kid": KID}).encode())
    body = _b64(json.dumps(["not", "an", "object"]).encode())
    signing = f"{head}.{body}".encode("ascii")
    token = f"{head}.{body}.{_b64(rsa.sign(signing, _PRIVATE, 'SHA-256'))}"
    assert now > 0

    async def scenario():
        state = JWKSState()
        verifier, client = make_verifier(state)
        with pytest.raises(TokenVerificationError):
            await verifier.verify(token)
        await client.aclose()

    asyncio.run(scenario())
