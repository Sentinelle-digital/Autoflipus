"""What the app may ask the AI. The prompts live here, so the server is no open door to Gemini."""
from __future__ import annotations

from collections.abc import Callable
from dataclasses import dataclass
from typing import Any

from pydantic import BaseModel, Field

PRIMARY_MODEL = "gemini-4-hydrogen"
LIGHT_MODEL = "gemini-3.5-flash-lite"


class ListingInput(BaseModel):
    text: str = Field(min_length=1, max_length=20_000)
    source: str = Field(default="", max_length=120)


class ScreenshotInput(BaseModel):
    # JPEG in base64: 3 million characters are about 2.2 MB.
    jpeg: str = Field(min_length=1, max_length=3_000_000, pattern=r"^[A-Za-z0-9+/]+=*$")


class NegotiationInput(BaseModel):
    vehicle: str = Field(min_length=1, max_length=300)
    place: str = Field(default="", max_length=160)
    asking_price: int = Field(ge=0, le=100_000_000)
    target_price: int = Field(ge=0, le=100_000_000)
    missing: str = Field(default="", max_length=1_000)
    notes: str = Field(default="", max_length=2_000)


class AuditListing(BaseModel):
    id: str = Field(min_length=1, max_length=300)
    title: str = Field(default="", max_length=120)
    price: int = 0
    year: int = 0
    mileage_km: int = 0
    source: str = Field(default="", max_length=120)
    text: str = Field(default="", max_length=220)


class AuditInput(BaseModel):
    listings: list[AuditListing] = Field(min_length=1, max_length=20)


@dataclass(frozen=True)
class Attempt:
    model: str
    thinking: str
    timeout: float


@dataclass(frozen=True)
class Task:
    name: str
    payload: type[BaseModel]
    parts: Callable[[Any], list[dict[str, Any]]]
    instruction: str
    schema: dict[str, Any]
    # Together under the 60 seconds after which Fly.io closes a silent connection.
    attempts: tuple[Attempt, ...] = (Attempt(PRIMARY_MODEL, "LOW", 25.0), Attempt(LIGHT_MODEL, "MINIMAL", 20.0))
    max_tokens: int = 4096
    # Counts on the daily allowance or takes a credit.
    counted: bool = True
    pro_only: bool = False


def _text(description: str) -> dict[str, Any]:
    return {"type": "STRING", "description": description}


def _integer(description: str) -> dict[str, Any]:
    return {"type": "INTEGER", "description": description}


def _choice(description: str, *values: str) -> dict[str, Any]:
    return {"type": "STRING", "format": "enum", "enum": list(values), "description": description}


def _texts(description: str) -> dict[str, Any]:
    return {"type": "ARRAY", "items": {"type": "STRING"}, "description": description}


def _object(properties: dict[str, Any], optional: tuple[str, ...] = ()) -> dict[str, Any]:
    required = [name for name in properties if name not in optional]
    return {"type": "OBJECT", "properties": properties, "required": required}


LISTING_SCHEMA = _object(
    {
        "brand": _text("Marque du véhicule (ex: Volkswagen, BMW)"),
        "model": _text("Modèle (ex: Golf, 320d)"),
        "version": _text("Finition / version exacte"),
        "year": _integer("Année de première immatriculation (ex: 2021)"),
        "mileageKm": _integer("Kilométrage en km (entier)"),
        "engine": _text("Cylindrée / motorisation (ex: 2.0 TDI)"),
        "fuel": _text("Essence, Diesel, Hybride, Électrique, ou À vérifier"),
        "powerHp": _integer("Puissance en chevaux DIN (ch/cv)"),
        "gearbox": _text("Manuelle, Automatique, ou À vérifier"),
        "euroStandard": _text("Norme Euro (ex: Euro 6d) ou Inconnue"),
        "askingPrice": {"type": "NUMBER", "description": "Prix demandé en EUR"},
        "originCountry": _choice("Pays probable de l'annonce", "BE", "FR", "DE", "OTHER"),
        "location": _text("Ville ou région indiquée"),
        "sellerType": _choice("Type de vendeur", "PRIVATE", "DEALER", "UNKNOWN"),
        "vin": _text("Numéro VIN 17 caractères si présent, sinon vide"),
        "equipment": _texts("Liste des équipements principaux détectés"),
        "missingFields": _texts("Données importantes absentes ou incertaines dans l'annonce"),
        "scamHints": _texts(
            "Signaux factuels de vigilance détectés dans le texte (acompte, livraison, urgence, prix suspect)"
        ),
    },
    optional=("version", "engine", "vin", "location"),
)
LISTING_INSTRUCTION = (
    "Tu es un assistant expert en négoce automobile BE/FR/DE. "
    "Extrais uniquement les informations factuelles présentes dans l'annonce fournie. "
    "Ne devine jamais un VIN ou un prix absent : place les données manquantes ou incertaines dans missingFields. "
    "Pour scamHints, ne signale que des indices vérifiables dans le texte (ex: demande d'acompte, paiement hors "
    "circuit, urgence, livraison douteuse) et jamais l'origine ou la nationalité d'une personne."
)


def _listing_parts(item: ListingInput) -> list[dict[str, Any]]:
    return [{"text": f"Plateforme source : {item.source}\n\nTexte de l'annonce :\n{item.text}"}]


def _screenshot_parts(item: ScreenshotInput) -> list[dict[str, Any]]:
    return [
        {"inlineData": {"mimeType": "image/jpeg", "data": item.jpeg}},
        {
            "text": "Cette capture d'écran montre une annonce de véhicule. Lis l'annonce affichée et ignore les "
            "menus et les autres annonces."
        },
    ]


def _negotiation_parts(item: NegotiationInput) -> list[dict[str, Any]]:
    lines = [
        f"Véhicule : {item.vehicle}",
        f"Pays / localisation : {item.place}",
        f"Prix demandé : {item.asking_price} €",
        f"Offre cible acheteur : {item.target_price} €",
    ]
    if item.missing:
        lines.append(f"Points à clarifier : {item.missing}")
    if item.notes:
        lines.append(f"Contexte / réparations estimées : {item.notes}")
    lines.append(
        "Rédige un message poli mais ferme pour obtenir un rendez-vous, demander VIN/Car-Pass/factures, et "
        "proposer l'offre cible sans agressivité."
    )
    return [{"text": "\n".join(lines)}]


def _audit_parts(item: AuditInput) -> list[dict[str, Any]]:
    lines = ["Annonces à contrôler :"]
    for ad in item.listings:
        text = ad.text.replace("\n", " ")
        lines.append(
            f"- id={ad.id} | titre={ad.title} | prix={ad.price} € | année={ad.year} | km={ad.mileage_km} | "
            f"source={ad.source} | texte={text}"
        )
    return [{"text": "\n".join(lines)}]


TASKS = {
    task.name: task
    for task in (
        Task("listing", ListingInput, _listing_parts, LISTING_INSTRUCTION, LISTING_SCHEMA),
        Task("screenshot", ScreenshotInput, _screenshot_parts, LISTING_INSTRUCTION, LISTING_SCHEMA),
        Task(
            "negotiation",
            NegotiationInput,
            _negotiation_parts,
            "Tu rédiges des messages de négociation automobile réalistes, courtois, directs et opérationnels en "
            "français et en néerlandais (pour la Belgique), adaptés à un acheteur-revendeur professionnel.",
            _object(
                {
                    "frenchMessage": _text(
                        "Message professionnel de négociation et demande de vérifications en français"
                    ),
                    "dutchMessage": _text("Message professionnel équivalent en néerlandais (Flandre/Belgique)"),
                    "negotiationStrategy": _text(
                        "Conseil tactique concis en français basé sur l'écart prix/km/documents"
                    ),
                }
            ),
            pro_only=True,
        ),
        Task(
            "audit",
            AuditInput,
            _audit_parts,
            "Tu es l'agent qualité de Flipus, une app d'achat-revente de véhicules d'occasion (voitures, motos, "
            "scooters, utilitaires, camions, camping-cars, quads) en Belgique et en Europe. Pour chaque annonce, "
            "décide si c'est une vraie offre de VENTE d'un véhicule entier. Mets keep=false pour : messages sans "
            "rapport (décès, funérailles, fêtes, religion, politique, emploi, logement, animaux, objets divers), "
            "demandes d'achat (« je cherche »), rachat de tous véhicules, pièces ou accessoires seuls, locations, "
            "mensualités de leasing, arnaques évidentes (prêt d'argent, crypto), et données absurdes (prix ou "
            "kilométrage impossibles pour le modèle). En cas de doute raisonnable sur une vraie voiture, garde-la.",
            _object(
                {
                    "verdicts": {
                        "type": "ARRAY",
                        "items": _object(
                            {
                                "id": _text("Identifiant de l'annonce, recopié tel quel"),
                                "keep": {
                                    "type": "BOOLEAN",
                                    "description": "true si c'est une vraie annonce de vente d'un véhicule entier, "
                                    "cohérente",
                                },
                                "reason": _text(
                                    "Si keep=false : raison courte en français (ex. « Avis de décès, pas un "
                                    "véhicule »)"
                                ),
                            }
                        ),
                    }
                }
            ),
            attempts=(Attempt(LIGHT_MODEL, "MINIMAL", 25.0),),
            max_tokens=2048,
            counted=False,
        ),
    )
}
