"""Limite d'appels par client (fenêtre glissante d'une minute, en mémoire du processus)."""
from __future__ import annotations

import threading
import time
from collections import deque


class ClientRateLimiter:
    def __init__(self, per_minute: int, *, clock=time.monotonic, max_clients: int = 50_000):
        self.per_minute = max(0, int(per_minute))
        self._clock = clock
        self._max_clients = max_clients
        self._hits: dict[str, deque[float]] = {}
        self._lock = threading.Lock()

    @property
    def enabled(self) -> bool:
        return self.per_minute > 0

    def allow(self, key: str) -> bool:
        if not self.enabled:
            return True
        now = self._clock()
        with self._lock:
            if len(self._hits) > self._max_clients:
                self._hits.clear()
            window = self._hits.setdefault(key or "unknown", deque())
            while window and now - window[0] >= 60.0:
                window.popleft()
            if len(window) >= self.per_minute:
                return False
            window.append(now)
            return True


def client_ip_of(request, *, trust_forwarded_for: bool, client_ip_header: str = "") -> str:
    """IP du client ; derrière un proxy de confiance, son en-tête dédié ou le dernier saut X-Forwarded-For.

    Fly.io ajoute l'adresse de l'application elle-même à la fin de X-Forwarded-For, la même pour tous les
    visiteurs : là-bas, seul Fly-Client-IP désigne le client (client_ip_header).
    """
    if client_ip_header:
        client_ip = request.headers.get(client_ip_header, "").strip()
        if client_ip:
            return client_ip
    if trust_forwarded_for:
        forwarded = request.headers.get("x-forwarded-for", "")
        hops = [hop.strip() for hop in forwarded.split(",") if hop.strip()]
        if hops:
            return hops[-1]
    return request.client.host if request.client else "unknown"
