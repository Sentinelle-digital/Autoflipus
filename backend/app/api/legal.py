from __future__ import annotations

import html
import re
from urllib.parse import parse_qs

from fastapi import APIRouter, HTTPException, Request
from fastapi.responses import HTMLResponse

from ..core.client_rate_limit import client_ip_of
from ..services.billing import OFFERS, seller_lines
from ..services.entitlements import EntitlementStoreError

CONTACT = "contact@flipus.be"
MAX_FORM_BYTES = 10_000
_EMAIL = re.compile(r"[^@\s<>,;:\"]+@[^@\s<>,;:\"]+\.[^@\s<>,;:\"]+")

# Read in the browser: nobody needs the app, or its key, to withdraw.
router = APIRouter()


def _page(title: str, body: str, status_code: int = 200) -> HTMLResponse:
    return HTMLResponse(
        '<!doctype html><html lang="fr"><head><meta charset="utf-8">'
        '<meta name="viewport" content="width=device-width,initial-scale=1">'
        f"<title>{title} · Flipus</title><style>body{{margin:0;background:#0b0d10;color:#e4e4e7;"
        "font:17px/1.6 system-ui,sans-serif}main{max-width:42rem;margin:auto;padding:2rem 1.25rem}"
        "h1{color:#ff7a1a;font-size:1.7rem;line-height:1.25}h2{font-size:1.15rem;margin-top:2rem;color:#fff}"
        "a{color:#ff9a4d}label{display:block;margin:1rem 0 .3rem}input{box-sizing:border-box;width:100%;"
        "padding:.7rem;border:1px solid #52525b;border-radius:.5rem;background:#18181b;color:#fff;font:inherit}"
        "button{margin-top:1.5rem;padding:.8rem 1.2rem;border:0;border-radius:.5rem;background:#ff7a1a;"
        "color:#111;font:inherit;font-weight:700;cursor:pointer}.note{border:1px solid #ff7a1a;"
        "border-radius:.5rem;padding:.8rem 1rem}dd{margin:0 0 .6rem;color:#fff}</style></head>"
        f"<body><main><h1>{title}</h1>{body}</main></body></html>",
        status_code=status_code,
    )


def _price(product: str) -> str:
    return f"{OFFERS[product].amount_cents / 100:.2f} €".replace(".", ",")


@router.get("/conditions-de-vente", response_class=HTMLResponse)
def sales_terms(request: Request) -> HTMLResponse:
    runtime = request.app.state.runtime
    lines = seller_lines(runtime.settings.seller_details.get_secret_value())
    seller = "<br>".join(html.escape(line) for line in lines) or "Complété ici avant l'ouverture de la vente."
    draft = (
        ""
        if runtime.billing.live
        else '<p class="note">Projet de conditions. Flipus Pro n\'est pas encore en vente : rien ne peut être débité.</p>'
    )
    price = _price("pro_monthly")
    return _page(
        "Conditions de vente de Flipus Pro",
        f"""{draft}
<h2>1. Le vendeur</h2><p>{seller}<br>E-mail : <a href="mailto:{CONTACT}">{CONTACT}</a></p>
<h2>2. Ce que tu achètes</h2><p>Flipus Pro est un abonnement à l'application Android Flipus. Il enlève les
limites de recherches, de résultats et de stock, et ajoute les alertes rapides. Le détail à jour est affiché dans
l'appli, page Compte, avant l'achat. Il faut un téléphone Android et une connexion internet.</p>
<h2>3. Le prix</h2><p>{price} par mois, toutes taxes comprises. Il n'y a pas d'autres frais. Le paiement se fait
sur la page sécurisée de Stripe : Flipus ne voit jamais ton numéro de carte. Si le prix change, tu es prévenu par
e-mail au moins 30 jours avant, et tu peux résilier sans frais.</p>
<h2>4. L'essai gratuit</h2><p>Une personne a droit à 14 jours gratuits, une seule fois. Si tu prends l'essai avec ta
carte, la date du premier paiement est affichée avant que tu valides. Un rappel t'est envoyé avant cette date. Si tu
annules avant, tu ne paies rien. Sinon, l'abonnement devient payant à cette date. Un essai commencé sans carte ne
devient jamais payant tout seul.</p>
<h2>5. Durée et résiliation</h2><p>L'abonnement est mensuel et se renouvelle chaque mois. Tu peux résilier à tout
moment dans l'appli : Compte, « Gérer ou résilier mon abonnement ». Tu gardes Pro jusqu'à la fin du mois payé, et plus
rien n'est débité ensuite.</p>
<h2>6. Droit de rétractation</h2><p>Tu as 14 jours à partir de ta commande pour changer d'avis, sans donner de
raison. Si tu as eu un essai gratuit, tu peux aussi te rétracter dans les 14 jours qui suivent le premier paiement.
Utilise la page <a href="/retractation">Renoncer au contrat ici</a>, ou écris à {CONTACT}. Tu reçois un accusé de
réception, et tu es remboursé en entier dans les 14 jours, sur le même moyen de paiement, même si tu as déjà utilisé
Pro.</p><p>Modèle de message : « Je renonce à mon contrat Flipus Pro. Commandé le : … Nom : … E-mail du compte
Flipus : … Date : … »</p>
<h2>7. Ce que Flipus garantit</h2><p>Tu bénéficies de la garantie légale de conformité pour les services numériques.
Si quelque chose ne marche pas, écris-nous : nous le réparons, ou nous te remboursons selon la loi. Les annonces
viennent de sites extérieurs : Flipus ne vend pas ces voitures. Les marges et estimations sont des aides, pas des
promesses. Vérifie toujours le véhicule et le vendeur avant de payer.</p>
<h2>8. Tes données</h2><p>Elles sont décrites dans la politique de confidentialité sur
<a href="https://flipus.be">flipus.be</a>.</p>
<h2>9. Un problème ?</h2><p>Écris d'abord à {CONTACT}. Sans solution, tu peux saisir gratuitement le
<a href="https://mediationconsommateur.be">Service de Médiation pour le Consommateur</a>. Le droit belge s'applique,
sans te retirer la protection de la loi du pays où tu habites.</p>""",
    )


async def _form(request: Request) -> dict[str, str]:
    body = b""
    async for chunk in request.stream():
        body += chunk
        if len(body) > MAX_FORM_BYTES:
            raise HTTPException(status_code=413, detail="payload_too_large")
    values = parse_qs(body.decode("utf-8", "replace"))
    # One line each: these texts go into an e-mail.
    return {key: " ".join(values.get(key, [""])[0].split())[:200] for key in ("name", "contract", "email", "confirm")}


def _withdrawal_form(values: dict[str, str], error: str = "") -> HTMLResponse:
    def field(name: str, label: str, kind: str = "text") -> str:
        value = html.escape(values.get(name, ""), quote=True)
        return (
            f'<label for="{name}">{label}</label>'
            f'<input id="{name}" name="{name}" type="{kind}" maxlength="200" required value="{value}">'
        )

    return _page(
        "Renoncer au contrat ici",
        "<p>Tu as 14 jours pour changer d'avis sur ton achat Flipus, sans donner de raison. Remplis ces trois lignes, "
        "puis confirme à l'étape suivante.</p>"
        + (f'<p class="note">{error}</p>' if error else "")
        + '<form method="post" action="/retractation">'
        + field("name", "Ton nom")
        + field("contract", "Ton contrat : l'e-mail de ton compte Flipus, ou le numéro de ta facture")
        + field("email", "E-mail où recevoir l'accusé de réception", "email")
        + "<button>Continuer</button></form>"
        "<p>Tu veux seulement arrêter le mois prochain ? Résilie plutôt dans l'appli, page Compte.</p>",
        422 if error else 200,
    )


@router.get("/retractation", response_class=HTMLResponse)
def withdrawal_page() -> HTMLResponse:
    return _withdrawal_form({})


@router.post("/retractation", response_class=HTMLResponse)
async def withdraw(request: Request) -> HTMLResponse:
    """Two steps, as the law asks: the declaration, then a separate button that confirms it."""
    runtime = request.app.state.runtime
    values = await _form(request)
    if not values["name"] or not values["contract"] or not _EMAIL.fullmatch(values["email"]):
        return _withdrawal_form(values, "Il manque une ligne, ou l'adresse e-mail n'est pas valable.")
    shown = "".join(
        f"<dt>{label}</dt><dd>{html.escape(values[key])}</dd>"
        for key, label in (("name", "Nom"), ("contract", "Contrat"), ("email", "Accusé de réception envoyé à"))
    )
    if values["confirm"] != "yes":
        hidden = "".join(
            f'<input type="hidden" name="{key}" value="{html.escape(values[key], quote=True)}">'
            for key in ("name", "contract", "email")
        )
        return _page(
            "Confirmer ta rétractation",
            f'<dl>{shown}</dl><form method="post" action="/retractation">{hidden}'
            '<input type="hidden" name="confirm" value="yes"><button>Confirmer la rétractation</button></form>'
            '<p><a href="/retractation">Revenir en arrière</a></p>',
        )
    client_ip = client_ip_of(
        request,
        trust_forwarded_for=runtime.settings.trust_forwarded_for,
        client_ip_header=runtime.settings.client_ip_header,
    )
    if not runtime.sales.withdrawal_limiter.allow(client_ip):
        return _page("Réessaie dans une minute", f"<p>Ou écris à {CONTACT}.</p>", 429)
    try:
        done = await runtime.sales.withdraw(values["name"], values["contract"], values["email"])
    except EntitlementStoreError:
        return _page(
            "Ta rétractation n'est pas enregistrée",
            f'<p>Le serveur a un problème. Réessaie, ou écris à <a href="mailto:{CONTACT}">{CONTACT}</a> : '
            "un simple e-mail suffit et compte autant.</p>",
            503,
        )
    mail = (
        "Un accusé de réception vient de partir par e-mail."
        if done.emailed
        else "L'e-mail d'accusé de réception aura du retard : garde une copie de cette page."
    )
    return _page(
        "Rétractation bien reçue",
        f"<p>Reçue le {done.received_at:%d/%m/%Y à %H:%M:%S} (UTC), référence <strong>{done.reference}</strong>.</p>"
        f"<dl>{shown}</dl><p>{mail} Tu seras remboursé dans les 14 jours, sur le moyen de paiement utilisé.</p>",
    )
