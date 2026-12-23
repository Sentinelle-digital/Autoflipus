"""Garde-fou réseau : refuse les adresses internes (SSRF) pour les URL fournies par les clients."""
from __future__ import annotations

import asyncio
import ipaddress
import socket
from urllib.parse import urlsplit

_BLOCKED_NAMES = {"localhost", "localhost.localdomain", "metadata", "metadata.google.internal"}


def _is_public_ip(ip: ipaddress.IPv4Address | ipaddress.IPv6Address) -> bool:
    if isinstance(ip, ipaddress.IPv6Address) and ip.ipv4_mapped is not None:
        ip = ip.ipv4_mapped
    return not (
        ip.is_private
        or ip.is_loopback
        or ip.is_link_local
        or ip.is_multicast
        or ip.is_reserved
        or ip.is_unspecified
    )


def is_public_host_literal(host: str) -> bool:
    """Contrôle sans DNS : nom interne connu ou IP littérale non publique → False."""
    name = (host or "").strip().strip("[]").rstrip(".").lower()
    if not name or name in _BLOCKED_NAMES or name.endswith((".local", ".internal", ".localhost")):
        return False
    try:
        return _is_public_ip(ipaddress.ip_address(name))
    except ValueError:
        return True


async def assert_public_url(url: str) -> None:
    """Résout l'hôte et lève ValueError si une des adresses est interne (à appeler avant chaque envoi)."""
    parts = urlsplit(url)
    host = parts.hostname or ""
    if parts.scheme.lower() != "https" or not is_public_host_literal(host):
        raise ValueError("url not allowed")
    loop = asyncio.get_running_loop()
    try:
        infos = await loop.getaddrinfo(host, parts.port or 443, type=socket.SOCK_STREAM)
    except OSError as exc:
        raise ValueError("host does not resolve") from exc
    for info in infos:
        if not _is_public_ip(ipaddress.ip_address(info[4][0])):
            raise ValueError("url resolves to an internal address")
