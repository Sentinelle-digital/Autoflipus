# Serveur de Flipus

Service Python/FastAPI qui collecte des annonces automobiles **publiques** pour Flipus, les normalise, les déduplique et envoie les alertes. Il gère aussi l'essai Pro, les paiements Stripe et la suppression de compte.

**En ligne** : `https://flipus-alertes.fly.dev` (Fly.io, Francfort), déployé par le workflow **Deploy alert server**. Il suit 2ememain, Marktplaats, Vroom, viaBOVAG et AutoTrack.

> **Périmètre légal** : pages publiques uniquement. Aucun compte, aucun login, aucun message privé, aucun groupe fermé, aucun contournement de CAPTCHA. `robots.txt` est appliqué strictement par défaut et chaque source dispose d'un mode « soft » qui ralentit puis met en pause une source en cas d'erreurs répétées. Un proxy autorisé ne désactive jamais `robots.txt`.

---

## 1. Architecture

```
backend/
├── app/
│   ├── main.py                 # FastAPI, lifespan, logging structuré, scheduler, /health + /health/ready
│   ├── runtime.py              # Assemblage des dépendances (repo, soft mode, rate limit, robots, fetcher, service)
│   ├── config.py               # Settings pydantic validés (AUTOFLIP_*, dev mode, proxy, bornes numériques)
│   ├── models.py               # Listing, ListingQuery (filtres + tri), ScrapeRunSummary, ParseResult
│   ├── cli.py                  # CLI : sources / stats / scrape
│   ├── api/
│   │   ├── routes.py           # /v1/* : auth, listings, latest, search, runs, stats, scrape, alertes
│   │   ├── account.py          # /v1/account : essai Pro et suppression de compte
│   │   ├── billing.py          # /v1/billing et webhook Stripe
│   │   ├── legal.py            # Conditions de vente et rétractation
│   │   └── serializers.py      # JSON Android (camelCase) + alias v1
│   ├── core/
│   │   ├── http.py             # Client HTTP poli : proxy, UA, retries, Retry-After, détection challenge
│   │   ├── proxy.py            # Validation/normalisation de AUTOFLIP_PROXY_URL
│   │   ├── firebase.py         # Service account google-auth (FCM/Firestore), transport httpx
│   │   ├── firebase_auth.py    # Vérification des jetons Firebase ID (JWKS Google, RS256, cache, rsa)
│   │   ├── logging.py          # Formatter JSON + configuration logging
│   │   ├── rate_limit.py       # Intervalle minimum + jitter par source, état persisté
│   │   ├── robots.py           # Parser robots.txt (groupes, wildcards, longest match) + cache
│   │   ├── soft_mode.py        # Circuit breaker par source (slow -> pause -> cooldown)
│   │   ├── normalize.py        # Prix, km, année, carburant, boîte, puissance, version, URL canonique, hash
│   │   ├── client_rate_limit.py # Limite d'appels par client
│   │   ├── net_guard.py        # Adresses internes refusées pour les webhooks
│   │   ├── quality.py          # Filtre des annonces hors sujet
│   │   ├── vehicle_brands.py   # Marque et modèle lus dans une recherche
│   │   └── errors.py           # RobotsDisallowed, SourcePaused, FetchBlocked, FetchFailed
│   ├── sources/
│   │   ├── base.py             # Contrat SourceAdapter (+ availability / access_note)
│   │   ├── autoscout24.py      # AutoScout24 BE/FR/DE/NL (__NEXT_DATA__) — robots_restricted
│   │   ├── classifieds.py      # 2dehands, 2ememain, Marktplaats (__NEXT_DATA__)
│   │   ├── mobilede.py         # Mobile.de (JSON-LD / données génériques) — robots_restricted
│   │   ├── vroom.py            # Vroom.be (cartes HTML)
│   │   ├── viabovag.py         # viaBOVAG.nl (cartes HTML + pagination /pagina-N)
│   │   ├── autotrack.py        # AutoTrack.nl (JSON-LD ItemList, page 1 uniquement)
│   │   ├── facebook_apify.py   # Facebook par Apify (non activé)
│   │   └── registry.py         # Registre + alias (mobile.de, 2dehands.be, AS24, viabovag.nl…)
│   ├── services/
│   │   ├── scraper_service.py  # Orchestration : fetch -> parse -> filtre -> dédup -> DB + logs + alertes/sync
│   │   ├── alerts.py           # Règles d'alertes, matching, webhooks et FCM HTTP v1
│   │   ├── firestore_sync.py   # Miroir Firestore REST optionnel des annonces
│   │   ├── newest_scan.py      # Dernières annonces de 2ememain et Marktplaats
│   │   ├── rule_store.py       # Règles d'alerte gardées dans Firestore
│   │   ├── entitlements.py     # Lecture du forfait
│   │   ├── trial.py            # Essai Pro
│   │   ├── billing.py, sales.py # Paiements Stripe, ouverture de la vente
│   │   ├── mailer.py           # E-mails
│   │   ├── account_deletion.py # Suppression de compte
│   │   ├── quality_audit.py    # Recontrôle des annonces enregistrées
│   │   └── scheduler.py        # Scheduler périodique par source (intervalles configurables)
│   └── storage/repository.py   # SQLite : listings, prix, runs, alertes, soft mode, rate limits, migrations
├── tests/                      # 415 tests pytest
├── Dockerfile
├── docker-compose.yml
├── requirements.txt / requirements-dev.txt
├── .env.example
└── .dockerignore
```

Flux : `POST /v1/scrape` (manuel), scheduler ou CLI → `ScrapeService` → `SourceAdapter.build_search_url()` → `HttpFetcher.fetch()` (mode soft, `robots.txt`, rate limit, proxy éventuel) → parseur → `Repository.upsert_listing()` (dédup + historique de prix) → `scrape_runs`, `source_state` et logs structurés.

---

## 2. État des sources

| Source | Pays | Parseur | Statut | État vérifié |
|---|---|---|---|---|
| `2dehands` | BE | `__NEXT_DATA__` (eBay Classifieds) | ✅ active | live, 30 annonces/page |
| `2ememain` | BE | `__NEXT_DATA__` (eBay Classifieds) | ✅ active | live, 30 annonces/page |
| `marktplaats` | NL | `__NEXT_DATA__` (eBay Classifieds) | ✅ active | live, 30 annonces/page |
| `vroom` | BE | Cartes HTML | ✅ active | live, 20 annonces/page |
| `viabovag` | NL | Cartes HTML + pagination `/auto/occasion/pagina-N` | ✅ active | page réelle téléchargée, 24 annonces/page, `robots.txt` autorise la pagination |
| `autotrack` | NL | JSON-LD `ItemList` | ✅ active (page 1) | page réelle téléchargée, 30 annonces ; `robots.txt` interdit `/aanbod/*` et les query strings → une seule page par cycle |
| `autoscout24` | BE/FR/DE/NL | `__NEXT_DATA__` | ⛔ `robots_restricted` | parseur validé, mais `robots.txt` interdit `/fr/lst?`, `/nl/lst?`, etc. → `robots_disallowed` |
| `mobilede` | DE | JSON-LD / données génériques | ⛔ `robots_restricted` | parseur testé, mais `robots.txt` interdit `search.html` → `robots_disallowed` |
| `facebook_marketplace`, `facebook_groups` | 6 pays | Apify (payant) | `not_configured` | codés, sans jeton Apify : inactifs |

**Sources non intégrées** : Gocar.be (Cloudflare 403 même sur la page d'accueil), Leboncoin (robots.txt interdit explicitement les robots), Autovlan (timeout), Gaspedaal (résultats de recherche avec query string interdits par robots.txt), Wallapop / Milanuncios / Coches.net (protections anti-bot). Il faut une API partenaire ou un flux autorisé avant de les ajouter.

> **AutoScout24 / Mobile.de et proxy** : les adaptateurs existent et utilisent le même `HttpFetcher` que les autres sources (donc le proxy configuré s'applique aussi à `robots.txt` et aux pages). Mais un proxy **ne change pas `robots.txt`** : ces deux sources restent en `robots_restricted` et ne s'activeront que si `robots.txt` autorise les pages de recherche (par exemple via une autorisation écrite ou une API partenaire). Le champ `availability` de `/v1/sources` et `access_note` expliquent ce statut à l'application.

**Ce que renvoie `/v1/sources`** : `availability` (`active` ou `robots_restricted`), `access_note`, `proxy_configured`, `last_run_status`, `last_run_finished_at`, `last_successful_scrape`, et `health` (mode soft de la source).

---

## 3. Installation locale

Prérequis : Python 3.12.

```bash
cd backend
python3 -m venv .venv
. .venv/bin/activate
pip install -r requirements-dev.txt
cp .env.example .env
```

Générer une clé API et la placer dans `AUTOFLIP_API_KEY` dans `.env` :

```bash
python -c "import secrets; print(secrets.token_urlsafe(32))"
```

Lancer l'API :

```bash
export API_KEY="<valeur de AUTOFLIP_API_KEY>"
uvicorn app.main:app --reload --port 8000
# Docs interactives (mode développement seulement) : http://127.0.0.1:8000/docs
# Santé (sans clé) :  http://127.0.0.1:8000/health
```

`.env` est chargé automatiquement par pydantic-settings. Ne commitez jamais `.env`, une clé API ou des identifiants proxy.

Lancer un cycle de scraping en CLI :

```bash
python -m app.cli sources
python -m app.cli scrape --sources 2dehands,2ememain,marktplaats,vroom --max-pages 1
python -m app.cli scrape --sources viabovag,autotrack --countries NL --max-pages 1
python -m app.cli scrape --sources 2dehands --countries BE --query golf --max-pages 2
python -m app.cli stats
python -m app.cli sync-firestore --limit 100
```

Tests :

```bash
pytest
```

---

## 4. Docker et déploiement

Le `Dockerfile` tourne en utilisateur non-root (`autoflip`, UID 10001), installe uniquement `requirements.txt`, expose le port 8000, utilise `PORT` si le plateforme l'injecte, déclare un `HEALTHCHECK` sur `/health` et lance `uvicorn` avec `exec` pour recevoir `SIGTERM`. `docker-compose.yml` monte un volume nommé `autoflip_data` sur `/data` pour conserver SQLite entre les redémarrages et reconstructions.

### Docker Compose (local / VPS)

```bash
cd backend
cp .env.example .env
python -c "import secrets; print(secrets.token_urlsafe(32))"
# Coller la valeur dans AUTOFLIP_API_KEY dans backend/.env (ne pas laisser vide en production)

docker compose build
docker compose up -d
docker compose ps
docker compose logs -f backend
```

Vérifier depuis l'hôte :

```bash
curl http://127.0.0.1:8000/health
# {"status":"ok","version":"0.3.0","database":"ok","proxy_configured":false,"auth_mode":"api_key","scheduler_enabled":false,"firestore_sync_enabled":false,"alert_rules":"local","plan_enforcement_enabled":true,"billing":"off",...,"sources_total":10}

export API_KEY="<valeur de AUTOFLIP_API_KEY>"
curl -H "X-API-Key: $API_KEY" http://127.0.0.1:8000/v1/sources
```

Arrêt :

```bash
docker compose down          # conserve le volume et la base SQLite
docker compose down -v       # supprime aussi le volume autoflip_data (données perdues)
```

### Docker sans Compose

```bash
cd backend
docker build -t autoflip-scraper:latest .
docker run -d --name autoflip-backend \
  --env-file .env \
  -p 8000:8000 \
  -v autoflip_data:/data \
  autoflip-scraper:latest
```

La base est stockée dans `/data/autoflip_scraper.db` (volume `autoflip_data`). `docker-compose.yml` exige un fichier `backend/.env` (créé à l'étape ci-dessus).

### Fly.io (hébergement utilisé)

`fly.toml` décrit une seule petite machine qui ne dort jamais. Le workflow **Deploy alert server** (`.github/workflows/deploy-server.yml`, lancé à la main) crée l'application `flipus-alertes`, envoie les secrets et vérifie `/health`. Secrets GitHub nécessaires : `FLY_API_TOKEN`, `AUTOFLIP_API_KEY`, `AUTOFLIP_FIREBASE_CREDENTIALS_JSON`. Le disque est effacé à chaque déploiement : les règles d'alerte sont gardées dans Firestore (`AUTOFLIP_ALERT_RULES_FIRESTORE_ENABLED=true`, collection `server_alert_rules`, interdite aux clients par `firestore.rules`).

### Paiements Stripe

Le serveur vend le forfait Pro (19,99 €/mois) et les packs de crédits IA (20 à 4,99 €, 60 à 11,99 €). Les prix sont dans `OFFERS` (`app/services/billing.py`), les mêmes que `OfferCatalog` dans l'application. Produits, prix et page de gestion sont créés dans Stripe par le serveur au premier usage.

| Route | Rôle |
|---|---|
| `POST /v1/billing/checkout` | Ouvre une page de paiement (`product` : `pro_monthly`, `credits_20`, `credits_60`) |
| `POST /v1/billing/portal` | Page Stripe pour résilier, changer de carte, télécharger ses factures |
| `POST /v1/billing/credits/consume` | Retire un crédit après une analyse au-delà du quota gratuit |
| `GET /v1/billing/status` | La vente est-elle ouverte pour ce compte, a-t-il réservé Pro |
| `POST /v1/billing/reservation` | Réserve Pro, sans carte |
| `GET /conditions-de-vente`, `GET` et `POST /retractation` | Pages publiques |
| `POST /stripe/webhook` | Appelée par Stripe, signature vérifiée |

- **Seul Stripe décide du plan** : à chaque webhook, le serveur relit les abonnements du client puis écrit `users/{uid}/entitlements/current`. Un webhook répété ou en retard ne change rien. Un achat de crédits n'est compté qu'une fois (reçu dans `users/{uid}/creditPurchases/{session}`).
- Un plan Pro donné à la main (sans `billingProvider`) n'est jamais modifié. Paiement refusé au renouvellement : l'accès reste pendant que Stripe réessaie.
- **Mode test** : la carte de test de Stripe est publique et l'APK aussi, donc seuls les comptes de `AUTOFLIP_STRIPE_TEST_UIDS` peuvent payer. Les autres voient « pas encore ouvert ».
- **Crédits IA en pause** : l'appli ouvre sans IA, donc le serveur refuse la vente des packs tant que `AUTOFLIP_STRIPE_CREDITS_ENABLED` n'est pas `true`. Un pack déjà payé reste crédité.
- **Essai Pro offert** : `POST /v1/account/trial` (jeton Firebase) démarre l'essai ou relit sa fin. Le reçu `trialGrants/{empreinte}` (SHA-256 de l'adresse, lisible par le serveur seul) reste après la suppression du compte : un compte recréé retrouve son ancienne date. Un compte e-mail doit d'abord confirmer son adresse (`403 email_not_verified`).
- **Réserver Pro** : tant que la vente est fermée, `POST /v1/billing/reservation` garde l'envie d'un compte dans `proReservations/{uid}` (sans carte) et prévient les comptes listés dans `serverConfig/owner` (champ `uids`). À l'ouverture, chacun est prévenu une fois, par e-mail et par notification. `GET /v1/billing/status` dit à l'appli si ce compte peut acheter.
- **Essai avec carte** : l'abonnement commence par les jours gratuits (14 pour une nouvelle adresse, ce qu'il reste pour un essai en cours, au moins 49 h car Stripe refuse moins de 48 h). La date du premier paiement est dans la réponse de `/checkout`, au-dessus du bouton de Stripe et dans l'appli. Un essai sans carte n'est jamais débité.
- **Rétractation** : `/retractation` (deux étapes, sans compte) enregistre la demande dans `withdrawals/{référence}`, envoie l'accusé de réception et prévient le vendeur, qui rembourse dans Stripe. Conditions : `/conditions-de-vente`.

#### Ouvrir la vente réelle

1. Secrets GitHub : `STRIPE_LIVE_SECRET_KEY`, `STRIPE_LIVE_WEBHOOK_SECRET`, `SELLER_DETAILS` (nom; adresse; numéro BCE; e-mail) et `SMTP_URL`. Les clés de test restent en place.
2. Dans Stripe (réel) : activer l'e-mail de rappel 7 jours avant la fin d'un essai, et vérifier que les paiements par carte sont actifs.
3. Dans `fly.toml` : `AUTOFLIP_TRIALS_RUN_UNTIL` à au moins 7 jours, `AUTOFLIP_SALES_OPEN = "true"`, puis **Deploy alert server**.

`/health` doit indiquer `"billing": "live"`. S'il manque quelque chose, il indique `"off"` et `sales_missing` donne les noms.

Mise en route : dans Stripe en mode test, créer un webhook vers `https://flipus-alertes.fly.dev/stripe/webhook` avec `checkout.session.completed`, `checkout.session.async_payment_succeeded` et `customer.subscription.created`, `updated`, `deleted`, `paused`, `resumed`. Mettre les secrets GitHub `STRIPE_SECRET_KEY`, `STRIPE_WEBHOOK_SECRET` et `STRIPE_TEST_UIDS`, puis lancer **Deploy alert server**. `/health` doit indiquer `"billing": "test"`.

### Suppression de compte

`DELETE /v1/account` (clé API et jeton Firebase du compte) efface tout, dans cet ordre : pages de paiement ouvertes et abonnements Stripe `app=flipus` (résiliés tout de suite, sans remboursement automatique), règles d'alerte, `users/{uid}` et ses collections dans Firestore, puis le compte de connexion. Si une étape échoue, la réponse est **503** `account_deletion_failed` et le compte reste utilisable : un nouvel appel reprend où le précédent s'est arrêté.

- Le compte de service doit pouvoir gérer Firebase Authentication (rôle « Administrateur Firebase Authentication », inclus dans la clé `firebase-adminsdk`). Le serveur le vérifie avant d'effacer quoi que ce soit.
- Le client Stripe et ses factures sont gardés pour la comptabilité.
- Un compte qui a payé en réel n'est pas supprimé si le serveur n'a pas la clé Stripe réelle : son abonnement continuerait.

### Analyses IA

Coupées par défaut (`AUTOFLIP_AI_ENABLED=false`). Pour les ouvrir :

1. Activer l'API Gemini payante sur le projet Google, obligatoire pour des utilisateurs en Europe.
2. Donner au serveur `AUTOFLIP_GEMINI_API_KEY`, ou laisser vide pour utiliser le compte de service Firebase.
3. Mettre `AUTOFLIP_AI_ENABLED=true` et déployer le serveur.
4. Construire l'application avec `FLIPUS_AI=on` (étape de build de `build-apk.yml`).

Chaque analyse est comptée avant l'appel et rendue si l'IA échoue. Au-delà du quota gratuit du jour, elle prend un crédit. Les analyses gratuites de tous les comptes s'arrêtent ensemble à `AUTOFLIP_AI_FREE_DAILY_BUDGET_USD`.

### Render

Un blueprint est fourni à la racine du dépôt : [`render.yaml`](../render.yaml). Dans Render : **New → Blueprint**, sélectionner le dépôt, renseigner `AUTOFLIP_API_KEY` (et `AUTOFLIP_PROXY_URL` si utilisé), puis déployer. Pour les alertes FCM/Firestore, ajouter `AUTOFLIP_FIREBASE_CREDENTIALS_JSON` (secret) et éventuellement `AUTOFLIP_FIREBASE_PROJECT_ID` ; laisser `AUTOFLIP_FIRESTORE_SYNC_ENABLED=false` tant que la synchronisation n'est pas voulue. Le blueprint monte un disque persistant de 1 Go sur `/data` et pointe le healthcheck sur `/health`. Sans disque persistant (offre gratuite), SQLite est éphémère : à réserver aux tests.

### Railway

1. Créer un service depuis le dépôt GitHub, avec **Root Directory = `backend`** (Railway détecte le `Dockerfile`).
2. Variables : `AUTOFLIP_API_KEY`, `AUTOFLIP_DEV_MODE=false`, `ENVIRONMENT=production`, `AUTOFLIP_DATABASE_PATH=/data/autoflip_scraper.db`, `AUTOFLIP_ROBOTS_ENFORCE=true`, éventuellement `AUTOFLIP_PROXY_URL` et `AUTOFLIP_SCHEDULER_ENABLED=true`. Railway injecte `PORT`, déjà supporté par le conteneur.
3. Ajouter un volume monté sur `/data` pour conserver SQLite, puis exposer le domaine HTTPS généré.

### VPS

Cloner le dépôt, créer `backend/.env`, puis lancer `docker compose up -d --build` derrière un reverse proxy HTTPS (Caddy, Traefik ou Nginx). Sauvegarder le volume `autoflip_data` (ou le fichier SQLite) régulièrement.

---

## 5. Sécurité de l'API

- **Par défaut (production)** : toutes les routes `/v1/*` exigent `X-API-Key` valide. Sans clé, clé incorrecte, ou si `AUTOFLIP_API_KEY` est vide, la réponse est **401** (`WWW-Authenticate: ApiKey`). Seuls `/`, `/health` et `/health/ready` restent publics.
- **Mode développement explicite uniquement** : `AUTOFLIP_DEV_MODE=true` ou `ENVIRONMENT=development` (ou `AUTOFLIP_ENVIRONMENT=development`). Sans ces variables, le mode par défaut est la production. `AUTOFLIP_DEV_MODE=false` avec `ENVIRONMENT=development` reste en mode développement (la variable `ENVIRONMENT` est explicite).
- **Générer une clé** : `python -c "import secrets; print(secrets.token_urlsafe(32))"` (ou `openssl rand -hex 32`). Mettez-la dans `AUTOFLIP_API_KEY` dans `.env` (local/Docker) ou dans les secrets de votre hébergeur. Ne la mettez jamais dans le dépôt, les logs ou l'APK ; côté Android, injectez-la via un secret de build et envoyez l'en-tête `X-API-Key`.
- La comparaison de clé utilise `secrets.compare_digest`. La clé n'est jamais journalisée ni exposée dans `/health` ; les échecs d'authentification sont journalisés avec le chemin et la présence d'une clé, jamais sa valeur. `/health` indique seulement `auth_mode` (`api_key` ou `development`) et `proxy_configured` (booléen).
- En production, un démarrage sans clé est signalé par un avertissement dans les logs et toutes les routes `/v1/*` retournent 401 jusqu'à configuration d'une clé.
- **Écritures d'alertes (`POST`/`PATCH`/`DELETE /v1/alerts`) avec `AUTOFLIP_PLAN_ENFORCEMENT_ENABLED=true`** : en plus de `X-API-Key`, un **jeton Firebase ID** est exigé dans `Authorization: Bearer <idToken>`. Le jeton est vérifié localement (`app/core/firebase_auth.py`, `rsa`) : algorithme `RS256`, `kid` et signature via les clés publiques JWKS de Google (`https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com`), `aud` = projet Firebase, `iss` = `https://securetoken.google.com/<projet>`, `exp`/`iat`/`auth_time` (tolérance 30 s), `sub` = uid Firebase (`[A-Za-z0-9_.-]{1,128}`). Les clés sont mises en cache selon `Cache-Control: max-age` ; un `kid` inconnu déclenche au plus un rechargement forcé toutes les 30 s. Réponses : `401 firebase_token_required` (en-tête absent ou mauvais schéma), `401 invalid_firebase_token` (jeton invalide), `403 user_id_mismatch`, `403 not_alert_owner`, `403 owner_change_forbidden`, `403 plan_upgrade_required`. Aucun jeton brut n'est journalisé (seul `firebase_token_rejected` avec la raison courte).

Exemple curl :

```bash
curl -H "X-API-Key: $API_KEY" http://127.0.0.1:8000/v1/listings
curl -H "X-API-Key: $API_KEY" http://127.0.0.1:8000/v1/listings/2dehands/m2478674161
```

Exemple Android (OkHttp) :

```kotlin
val request = Request.Builder()
    .url("https://api.example.com/v1/listings?source=2dehands")
    .header("X-API-Key", BuildConfig.AUTOFLIP_API_KEY)
    .build()
```

---

## 6. API REST

### Routes

| Méthode | Route | Rôle |
|---|---|---|
| GET | `/` | Nom, version, liens docs et health (sans clé) |
| GET | `/health`, `/health/ready` | Santé complète : base (`ok`/`error`), `auth_mode`, `proxy_configured`, `scheduler_enabled`, `sources_total` ; **503** si la base est indisponible |
| GET | `/v1/sources` | Adaptateurs, pays, intervalle, `availability`, `access_note`, `last_run_status`, `last_successful_scrape`, santé soft mode |
| GET | `/v1/sources/health` | Santé soft mode par source + dernier run + dernier succès |
| GET | `/v1/listings` | Liste filtrée + pagination + tri (voir ci-dessous) |
| GET | `/v1/listings/latest` | Dernières annonces : `limit` (1–100), `source` (répétable), `country` |
| GET | `/v1/listings/search` | Recherche plein texte : `q` **obligatoire**, mêmes filtres/tri/pagination que `/v1/listings` |
| GET | `/v1/listings/{source}/{listing_id}` | Détail d'une annonce |
| GET | `/v1/listings/{source}/{listing_id}/history` | Historique des prix |
| POST | `/v1/scrape` | Lance un cycle manuel, avec l'en-tête `X-Admin-Token` : `{"sources":["2dehands"],"countries":["BE"],"query":"","max_pages":1}` |
| GET | `/v1/scrape/runs` | Historique des cycles : `source`, `status`, `limit` (1–100), `offset`; réponse paginée (`runs`, `total`, `limit`, `offset`, `has_next`) |
| POST | `/v1/alerts` | Crée une règle d'alerte (recherche sauvegardée + webhook et/ou token FCM) |
| GET | `/v1/alerts` | Liste les règles (`enabled`, `limit`, `offset`) ; le token FCM brut n'est jamais renvoyé ; avec contrôle actif, jeton Firebase exigé et règles du propriétaire uniquement |
| GET / PATCH / DELETE | `/v1/alerts/{id}` | Détail, mise à jour partielle ou suppression d'une règle (et de ses événements) ; `GET`/`PATCH`/`DELETE` exigent le propriétaire (et un jeton Firebase avec contrôle actif) |
| GET | `/v1/alerts/{id}/events` | Événements et statuts de livraison d'une règle (propriétaire uniquement avec contrôle actif) |
| GET | `/v1/alert-events` | Événements (`alert_id`, `status`, pagination) ; avec contrôle actif, seulement ceux des règles du propriétaire authentifié |
| POST | `/v1/account/trial` | Démarre l'essai Pro ou relit sa fin |
| PUT | `/v1/account/browsers` | Affiche aussi les alertes du compte dans ce navigateur (5 au plus, Pro ou essai) |
| POST | `/v1/account/browsers/remove` | Coupe les alertes dans ce navigateur (tous les forfaits) |
| POST | `/v1/account/browsers/test` | Envoie une notification d'essai à ce navigateur |
| PUT | `/v1/account/followed` | Remplace la liste des annonces suivies du compte (30 au plus, Pro ou essai). Une liste vide arrête le suivi |
| POST | `/v1/ai/{listing,screenshot,negotiation,audit}` | Analyse IA, comptée sur le compte. **503** `ai_not_configured` tant que l'IA est coupée |
| DELETE | `/v1/account` | Supprime le compte du jeton Firebase : abonnement, alertes, données, connexion (voir « Suppression de compte ») |
| GET | `/v1/stats` | Compteurs annonces / runs / alertes, `last_successful_scrapes` par source + santé des sources |

### Filtres, tri et pagination de `/v1/listings` et `/v1/listings/search`

- `q` : recherche texte (titre, marque, modèle, version, description, carburant, boîte, localisation)
- `source` : répétable (`?source=2dehands&source=vroom`), alias acceptés (`2dehands.be`, `vroom.be`, `viabovag.nl`…)
- `country` : code ISO 2 lettres (`BE`, `NL`, `DE`…)
- `brand`, `model`, `fuel`, `gearbox`, `body_type` : égalité insensible à la casse
- `min_price`, `max_price` (≥ 0), `min_year`, `max_year` (1950–2039), `min_mileage_km`, `max_mileage_km` (≥ 0)
- `updated_since` : date/heure ISO 8601 ; ne renvoie que les annonces dont `last_seen_at` est supérieur ou égal (synchronisation incrémentale)
- `sort` : `recent` (défaut), `price_asc`, `price_desc`, `mileage_asc`, `mileage_desc`, `year_asc`, `year_desc`
- `page` (≥ 1), `page_size` (1–100, défaut 25)

Réponse : `{"items": [...], "total": N, "page": 1, "page_size": 25, "total_pages": K, "has_next": bool, "has_previous": bool}`. Les plages incohérentes (`min_price > max_price`, etc.) retournent **422**.

Exemples :

```bash
export API_KEY="<votre cle>"

# Liste paginée + tri par prix
curl -H "X-API-Key: $API_KEY" \
  "http://127.0.0.1:8000/v1/listings?source=2dehands&q=ford&max_price=15000&page=1&page_size=20&sort=price_asc"

# Recherche avec filtres
curl -H "X-API-Key: $API_KEY" \
  "http://127.0.0.1:8000/v1/listings/search?q=audi&fuel=Diesel&gearbox=Automatique&min_year=2020&max_year=2022&country=BE&sort=mileage_asc"

# Dernières annonces NL
curl -H "X-API-Key: $API_KEY" \
  "http://127.0.0.1:8000/v1/listings/latest?limit=20&country=NL&source=viabovag&source=autotrack"

# Détail + historique
curl -H "X-API-Key: $API_KEY" \
  "http://127.0.0.1:8000/v1/listings/2dehands/m2478674161"
curl -H "X-API-Key: $API_KEY" \
  "http://127.0.0.1:8000/v1/listings/2dehands/m2478674161/history"

# Scrape manuel
curl -X POST -H "X-API-Key: $API_KEY" -H "X-Admin-Token: $ADMIN_TOKEN" -H "Content-Type: application/json" \
  -d '{"sources":["2dehands","viabovag"],"countries":["BE","NL"],"max_pages":1}' \
  "http://127.0.0.1:8000/v1/scrape"

# Alerte webhook sur les nouvelles annonces Ford en Belgique
curl -X POST -H "X-API-Key: $API_KEY" -H "Content-Type: application/json" \
  -d '{"name":"Ford BE","query":"ford","sources":["2dehands"],"countries":["BE"],"max_price":15000,"webhook_url":"https://example.com/hooks/autoflip"}' \
  "http://127.0.0.1:8000/v1/alerts"
curl -H "X-API-Key: $API_KEY" "http://127.0.0.1:8000/v1/alert-events"

# Synchronisation incrémentale des annonces
curl -H "X-API-Key: $API_KEY" \
  "http://127.0.0.1:8000/v1/listings?updated_since=2026-12-20T00:00:00Z&page_size=100"

# Historique des runs (filtré + paginé)
curl -H "X-API-Key: $API_KEY" \
  "http://127.0.0.1:8000/v1/scrape/runs?source=2dehands&status=ok&limit=10&offset=0"

# Santé, sources et stats
curl http://127.0.0.1:8000/health
curl -H "X-API-Key: $API_KEY" http://127.0.0.1:8000/v1/sources
curl -H "X-API-Key: $API_KEY" http://127.0.0.1:8000/v1/stats
```

Les statuts de run sont : `ok`, `robots_disallowed`, `blocked`, `paused`, `error`, `unsupported_country`.

### Format des annonces (aligné Android)

`/v1/listings`, `/v1/listings/latest`, `/v1/listings/search`, le détail et `history` utilisent le même objet annonce, en **camelCase** pour correspondre aux modèles Kotlin `Vehicle` / `LiveWebListing` :

| Champ | Type | Notes |
|---|---|---|
| `id`, `source`, `sourceId` | string | `id = "<source>:<sourceId>"` |
| `sourcePlatform`, `sourceDomain` | string | nom interne de la source et domaine de l'URL |
| `title`, `brand`, `model`, `version` | string | `version` = finition/trim sans répéter marque et modèle |
| `year`, `mileageKm` | int | `0` si inconnu (comme les défauts Kotlin) |
| `price`, `askingPrice` | float / null | `price` nullable ; `askingPrice = price ?? 0.0` pour Kotlin |
| `currency` | string | `EUR` par défaut |
| `fuel`, `gearbox`, `bodyType` | string | valeurs canoniques (`Essence`, `Diesel`, `Manuelle`, `Automatique`…) |
| `powerHp` | int | `0` si inconnu ; ex. « 60 kW (82 Ch) » → `82` |
| `doors`, `seats` | int | `0` si inconnu |
| `equipment` | string[] | options/équipements quand la source les expose |
| `location`, `country`, `originCountry` | string | `country` = code ISO 2 lettres |
| `sellerType` | string | `PRIVATE`, `DEALER` ou `UNKNOWN` (enum Kotlin `SellerType`) |
| `sellerName`, `sellerPhone` | string | vendeur public si présent |
| `url`, `listingUrl` | string | URL publique de l'annonce |
| `imageUrl`, `images` | string / string[] | première image + galerie complète dédupliquée |
| `summary`, `description` | string | résumé court et description |
| `publishedLabel` | string | date relative fournie par la source |
| `firstSeen`, `lastSeen` | ISO 8601 UTC | première et dernière observation |
| `isActive` | bool | annonce active |
| `fingerprint`, `canonicalUrl`, `dedupHash` | string | empreinte contenu, URL canonique et hash de déduplication |
| `extra` | object | données spécifiques source (`raw` pour AutoScout24 / Classifieds / Mobile.de / viaBOVAG / AutoTrack, `subtitle`/`sellerLine` pour Vroom) et `alternative_sources` après fusion de doublons |
| `seller_type`, `source_listing_id`, `mileage_km`, `image_url`, `first_seen_at`, `last_seen_at`, `is_active`, `canonical_url`, `dedup_hash` | alias | compatibilité v1 (snake_case), dépréciés pour les nouveaux clients Android |

Champs prêts pour le scoring de marge / anti-arnaque : `price`, `year`, `mileageKm`, `powerHp`, `gearbox`, `fuel`, `bodyType`, `sellerType`, `sellerPhone`, `description`, `images`, `firstSeen`/`lastSeen`, `extra`.

---

## 7. Comportement de scraping, déduplication et persistance

- **Rate limiting** : intervalle minimum par source (2dehands/2ememain/Marktplaats 7 s, Vroom 8 s, viaBOVAG/AutoTrack 9 s, Mobile.de 10 s, AutoScout24 12 s) × multiplicateur global × multiplicateur soft mode, plus jitter aléatoire (`AUTOFLIP_JITTER_SECONDS`). Les requêtes d'une même source sont sérialisées. Le prochain créneau autorisé par source est **persisté dans SQLite** (`rate_limit_state`) et restauré au redémarrage ; l'horloge utilisée est epoch (`time.time`).
- **Soft mode** : après N échecs consécutifs (403, 429, 5xx, réseau), la source est ralentie (`AUTOFLIP_SOFT_SLOW_MULTIPLIER`), puis mise en pause (`AUTOFLIP_SOFT_COOLDOWN_SECONDS`). Un refus `robots.txt` n'est **pas** compté comme échec transitoire. L'état est persisté dans `source_state` et rechargé au démarrage.
- **Déduplication** :
  1. clé primaire `(source, source_listing_id)` : mise à jour de l'annonce existante et historique de prix si le prix change ;
  2. URL canonique (`canonical_url` : http→https, `www.` retiré, paramètres de tracking `utm_*`/`gclid`/`fbclid`/`ref`… retirés, query triée, fragment retiré) : une annonce identique vue via une autre URL/source est fusionnée ;
  3. hash `SHA-256` tronqué sur `titre normalisé + prix + kilométrage + année` (`dedup_hash`) : fusion uniquement si au moins **deux des trois signaux numériques** (prix, km, année) sont présents et si le pays est identique, pour éviter de fusionner deux voitures différentes qui partagent juste un titre.
  En cas de doublon, aucune nouvelle ligne n'est créée : `last_seen_at` est mis à jour, les images sont unifiées et la provenance est ajoutée dans `extra.alternative_sources` (`source`, `sourceId`, `country`, `url`, `price`, `currency`, `seenAt`). Le compteur `listings_duplicates` apparaît dans `/v1/scrape` et `/v1/scrape/runs`. Un changement de prix sur une même annonce `(source, source_listing_id)` reste un `updated` avec point d'historique, pas un doublon.
- **Historique de prix** : un point à la création puis à chaque changement de prix uniquement.
- **Anti-bot** : une page 200 dont le titre contient « Just a moment… », « Access denied », « Zugriff verweigert », etc. est traitée comme un blocage (`FetchBlocked`), pas comme une page vide.
- **Robots.txt** : respecté strictement par défaut (`AUTOFLIP_ROBOTS_ENFORCE=true`) ; aucun contournement de CAPTCHA, login ou compte privé.
- **Migrations** : au démarrage, `Repository` ajoute les colonnes manquantes (listings, runs) et backfill `canonical_url`, `dedup_hash`, `images` pour les bases v1.

### Healthchecks et logs structurés

- `/health` et `/health/ready` vérifient la base (`SELECT 1`) et renvoient `503` avec `status=degraded` si elle ne répond pas. Le `HEALTHCHECK` Docker utilise `/health` sur le port `PORT`.
- `AUTOFLIP_LOG_LEVEL` (`DEBUG`/`INFO`/`WARNING`/`ERROR`/`CRITICAL`, validé au démarrage) et `AUTOFLIP_LOG_JSON=true` pour des lignes JSON (timestamp, level, logger, message, champs structurés : `event`, `request_id`, `method`, `path`, `status`, `duration_ms`, `source`, `country`, `listings_created`, etc.).
- Chaque requête HTTP reçoit un en-tête `X-Request-ID` (repris s'il est fourni, généré sinon) et un log `http_request`. Les événements `api_auth_failed`, `http_request_error`, `scrape_run_finished` et `scheduler_error` sont structurés ; aucune clé ni identifiant proxy n'est journalisé.

---

## 8. Scheduler

Le scheduler s'active avec `AUTOFLIP_SCHEDULER_ENABLED=true` dans le processus API. Il tourne en arrière-plan, se réveille toutes les 2 s et lance chaque source dont l'intervalle est écoulé, sans qu'une source lente retarde les autres :

- `AUTOFLIP_SCHEDULER_INTERVAL_MINUTES` : intervalle par défaut (1–1440, défaut 15).
- `AUTOFLIP_SCHEDULER_SOURCE_INTERVALS` : surcharges par source, format `2dehands:15,vroom:60,viabovag:30` (minutes, 1–1440). Format invalide = erreur de validation au démarrage.
- `AUTOFLIP_SCHEDULER_SOURCES` : sources à planifier (vide = tous les adaptateurs). Utiliser de préférence les sources actives (`2ememain,marktplaats,vroom,viabovag,autotrack` ; `2dehands` montre les mêmes annonces que `2ememain`).
- `AUTOFLIP_SCHEDULER_COUNTRIES`, `AUTOFLIP_SCHEDULER_QUERY`, `AUTOFLIP_SCHEDULER_MAX_PAGES` : paramètres communs.
- Une erreur sur une source n'arrête pas les autres ; le scheduler reste vivant après une exception.
- `POST /v1/scrape` reste disponible pour un scrape manuel immédiat. `/v1/sources` et `/v1/stats` exposent `last_successful_scrape` par source (dernier run `ok`), `last_run_status` et l'état soft mode.

Le premier passage d'une source après un démarrage enregistre ce qui est déjà en ligne sans envoyer d'alerte.

### Dernières annonces de 2ememain et Marktplaats (`app/services/newest_scan.py`)

L'ordre par défaut de ces sites n'est pas « plus récent d'abord » : les annonces payées remplissent les premières pages (environ 50 sur 2ememain, constaté le 24/12/2026), puis viennent les annonces gratuites, de la plus récente à la plus ancienne. Le tri par date demande une connexion et `/lrp/api/search` est interdit par `robots.txt`. Le serveur cherche donc la page où commencent les annonces gratuites (28 pages et quelques, une seule fois), puis relit seulement cette page à chaque passage (1 à 3 requêtes).

- `2ememain` : une seule liste pour toutes les voitures.
- `marktplaats` : une liste par marque, car les annonces payées remplissent les 167 pages de la liste complète. La marque est lue dans le texte de la recherche (`golf 7` → Volkswagen, `app/core/vehicle_brands.py`). Une recherche sans marque ni modèle ne reçoit donc pas d'alerte rapide de Marktplaats.
- Aucune requête si aucune alerte active ne concerne la source.
- Limites : une annonce payée dès sa publication n'est pas vue (elle est rangée avec les autres annonces payées) ; plus il y a de marques suivies sur Marktplaats, plus un tour est long (au moins 7 s par page) ; les annonces publiées pendant un redémarrage ne sont pas signalées.
- Vérifier sur les vrais sites, sans notification ni écriture : `python -m app.cli check-newest`, ou le workflow **Check alert server** (`.github/workflows/check-server.yml`) qui le lance sur le serveur en ligne.
- `AUTOFLIP_SCHEDULER_NEWEST_FIRST=false` revient à la lecture de la page 1.

### Annonces suivies (`app/services/followed.py`)

L'application envoie les annonces du stock pas encore achetées. Le serveur rouvre chaque page toutes les 3 heures (`AUTOFLIP_FOLLOWED_CHECK_MINUTES`), une page par site toutes les 30 secondes, et prévient le téléphone d'une baisse de prix ou d'une annonce retirée (deux lectures 404 ou 410 de suite).

- Sites lus : 2ememain, 2dehands, Marktplaats, Vroom, ViaBOVAG et AutoTrack. Pour les autres, et pour une page que le serveur ne peut pas lire, la vérification quotidienne du téléphone continue et notifie.
- La liste est gardée dans Firestore (`server_followed_adverts`, un document par compte) si `AUTOFLIP_ALERT_RULES_FIRESTORE_ENABLED=true`. Elle est effacée avec le compte.
- Un site qui bloque est laissé tranquille 1 heure, puis de plus en plus longtemps, jusqu'à 24 heures.
- Vérifier sur les vrais sites, sans notification : workflow **Check alert server** avec `check = prices`.

---

## 8 bis. Alertes serveur et synchronisation Firestore

### Alertes (`/v1/alerts`)

Les règles d'alerte sont stockées dans SQLite (`alert_rules`, `alert_events`) et évaluées **uniquement à la création d'une nouvelle annonce** (`listings_created`) pendant un scrape : une mise à jour de prix ou un doublon fusionné ne redéclenche pas d'alerte. Les filtres reprennent ceux de `/v1/listings` : `query`, `sources` (alias acceptés, sources inconnues refusées en 422), `countries`, `brand`, `model`, `fuel`, `gearbox`, `body_type`, `min_price`/`max_price`, `min_year`/`max_year`, `min_mileage_km`/`max_mileage_km`. Les plages incohérentes sont refusées en 422.

Chaque règle peut livrer sur un ou plusieurs canaux :

- `webhook_url` : `POST` JSON (timeout `AUTOFLIP_ALERT_WEBHOOK_TIMEOUT_SECONDS`) avec `event=new_listing`, `eventId`, `createdAt`, `alert` (`id`, `name`) et `listing` (champs camelCase proches de l'API Android : `id`, `source`, `sourceId`, `title`, `price`, `url`, `imageUrl`, `images`, etc.). Un statut HTTP hors 2xx est enregistré comme échec.
- `fcm_token` : notification push Firebase Cloud Messaging **HTTP v1** (`https://fcm.googleapis.com/v1/projects/<project>/messages:send`) avec notification (`title`, `body`) et `data` (`eventId`, `alertId`, `source`, `sourceId`, `url`). Le token brut est stocké en base mais **jamais renvoyé par l'API** (`fcm_token_configured` boolean) ni journalisé.
- Sans cible configurée, l'événement est conservé en base avec le canal `stored`.

Si plusieurs règles du même téléphone trouvent la même annonce, une seule notification est envoyée ; les autres règles gardent l'événement avec le canal `stored`.

Un événement est créé par `(règle, canal, annonce)` avec un statut `stored`, `sent` ou `failed` ; une erreur de livraison est enregistrée (`error`, `delivered_at` reste `null`) sans faire échouer le scrape. `POST /v1/alerts` et `PATCH /v1/alerts/{id}` valident les filtres ; `DELETE` supprime aussi les événements de la règle. Chaque règle accepte un champ `userId` ou `user_id` (uid Firebase, optionnel, non renvoyé par l'API) qui identifie son propriétaire ; l'alias camelCase `userId` envoyé par Android est équivalent, envoyer les deux clés dans le même corps est refusé en 422.

**Propriétaire et authentification :**

- Avec `AUTOFLIP_PLAN_ENFORCEMENT_ENABLED=true`, `POST /v1/alerts` et `PATCH /v1/alerts/{id}` exigent un **jeton Firebase ID** valide (`Authorization: Bearer <idToken>`, en plus de `X-API-Key`). L'uid vérifié (`sub`) est la **seule** source de vérité : le `userId` du corps est optionnel, doit être vide ou égal à cet uid (sinon `403 user_id_mismatch`), et c'est toujours l'uid vérifié qui est stocké comme propriétaire. Un client ne peut donc pas emprunter l'uid d'un compte Pro pour contourner le plan.
- `GET /v1/alerts`, `GET /v1/alerts/{id}`, `GET /v1/alerts/{id}/events` et `GET /v1/alert-events` : avec le contrôle actif, exigent le jeton Firebase et ne renvoient que les règles (et leurs événements) dont l'uid vérifié est propriétaire. `401` sans jeton valide, `404` si l'identifiant n'existe pas, `403 not_alert_owner` pour la règle ou les événements d'un autre compte ou d'une règle sans propriétaire ; un filtre `alert_id` sur `/v1/alert-events` ne renvoie rien pour la règle d'un autre compte.
- `PATCH /v1/alerts/{id}` : l'authentification et la propriété sont vérifiées avant de valider le corps. Si la règle a déjà un propriétaire, l'appelant doit être ce propriétaire (`403 not_alert_owner`) et tout `userId` différent dans le corps est refusé (`403 owner_change_forbidden`). Une règle historique sans propriétaire ne peut être ni modifiée ni supprimée via l'API sous contrôle actif (`403 not_alert_owner`) : aucune récupération par devinette d'identifiant.
- `DELETE /v1/alerts/{id}` : avec le contrôle actif, exige le jeton Firebase et le propriétaire. `401 firebase_token_required`/`invalid_firebase_token` sans jeton valide (avant toute lecture), `404` si la règle n'existe pas, `403 not_alert_owner` si la règle appartient à un autre compte ou n'a pas de propriétaire (règle legacy non revendiquée). La suppression n'est **pas** bloquée par le plan : un propriétaire redescendu en Gratuit peut supprimer sa propre règle (l'envoi ignore déjà les règles downgrade).
- **Mode legacy** (`AUTOFLIP_PLAN_ENFORCEMENT_ENABLED=false`) : aucun jeton n'est exigé (y compris pour `DELETE` et les lectures `GET /v1/alerts*`, qui restent à clé API seule), mais une règle qui a un propriétaire ne peut jamais être réattribuée (`403 owner_change_forbidden`). Mode réservé au développement.
- Le projet Firebase utilisé pour `aud`/`iss` et le JWKS est `AUTOFLIP_FIREBASE_PROJECT_ID`, sinon `project_id` du service account (`AUTOFLIP_FIREBASE_CREDENTIALS_JSON`, `AUTOFLIP_FIREBASE_CREDENTIALS_FILE` ou `GOOGLE_APPLICATION_CREDENTIALS`). Sans projet résolu, les écritures avec contrôle actif sont refusées (401).
- La vérification des jetons utilise `rsa` (déjà dans `requirements.txt`) et les clés JWKS de Google ; les tests utilisent un serveur JWKS simulé et des jetons signés localement. Si les clés JWKS de Google sont indisponibles (erreur réseau ou HTTP), la réponse est `503 firebase_auth_unavailable` avec `Retry-After: 5` (et non `401 invalid_firebase_token`).

**Contrôle du plan :** avec `AUTOFLIP_PLAN_ENFORCEMENT_ENABLED=true`, le document `users/{uid}/entitlements/current` de l'uid vérifié (lu via Firestore REST avec le service account) doit indiquer un plan `PRO` ou `BUSINESS`, ou un essai actif (`trialEndsAt` futur). Sinon la réponse est `403` avec `plan_upgrade_required` sur `POST`/`PATCH` (pas sur `DELETE`). Au moment d'envoyer une alerte, le service relit le plan (cache `AUTOFLIP_ENTITLEMENT_CACHE_SECONDS`, 60 s par défaut ; en cas d'erreur, cache négatif de 30 s maximum) et ignore la règle si l'utilisateur est redescendu en Gratuit : une règle existante ne continue donc pas à notifier après un downgrade. Sans plan ou si Firestore est injoignable, la fonction reste verrouillée (fail closed). Il est actif par défaut (`true`), mais `.env.example` le met à `false` pour le développement : remets `true` en production. Pour FCM, fournir un service account via `AUTOFLIP_FIREBASE_CREDENTIALS_JSON` ou `AUTOFLIP_FIREBASE_CREDENTIALS_FILE` / `GOOGLE_APPLICATION_CREDENTIALS` (`google-auth` est dans `requirements.txt`) ; sans identifiants, l'événement est marqué `failed` avec un message explicite.

### Synchronisation Firestore (optionnelle)

Avec `AUTOFLIP_FIRESTORE_SYNC_ENABLED=true` et un service account Firebase, chaque scrape miroite les annonces créées ou mises à jour vers Firestore via l'API REST (`PATCH`), dans la collection `AUTOFLIP_FIRESTORE_COLLECTION` (défaut `autoflip_listings`). L'identifiant du document est `<source>_<sourceId>` assaini ; les champs sont les champs camelCase de l'annonce (`id`, `sourceId`, `title`, `price`, `year`, `mileageKm`, `images`, `url`, `sellerType`, `firstSeen`, `lastSeen`, `isActive`, etc.). Lors d'un scrape complet sans filtre de recherche (dernière page atteinte, au moins une annonce vue), les annonces actives de la même source et du même pays qui n'ont pas été revues sont désactivées (`is_active = 0`) : elles disparaissent de `/v1/listings` et sont miroitées avec `isActive: false`. Un scrape filtré par `query` ou limité par `max_pages` ne désactive rien. Les échecs sont journalisés (`firestore_sync_failed`) sans changer le statut `ok` du scrape. Backfill manuel : `python -m app.cli sync-firestore --limit 100` (sans `--limit` : toutes les annonces). Le projet Firebase est lu dans `AUTOFLIP_FIREBASE_PROJECT_ID` ou dans le service account.

Côté Android, `autoflip_listings` est lu par `FirestoreListingReader` lorsque l'utilisateur est connecté (les règles Firestore autorisent la lecture aux utilisateurs authentifiés et interdisent l'écriture client ; le backend écrit avec son service account, qui contourne les règles). `ServerAlertSync` synchronise chaque recherche sauvegardée active vers `/v1/alerts` avec le jeton FCM de l'appareil, l'uid du compte (`userId`) et le **jeton Firebase ID** du compte connecté (`Authorization: Bearer`, résolu une fois par synchronisation) (`AUTOFLIP_BACKEND_URL` et `AUTOFLIP_API_KEY` dans `.env` à la racine ou les secrets de build) ; `AutoFlipMessagingService` affiche les notifications reçues. Les alertes serveur sont une fonction Pro : en mode local ou en plan Gratuit, `ServerAlertSync` supprime les règles distantes existantes (avec le jeton Firebase du compte, exigé par `DELETE`) et n'en crée plus. À la déconnexion, `signOutUser` appelle `ServerAlertSync.deleteAllRemote` avant `Firebase.auth.signOut()` : chaque règle mappée est supprimée avec le jeton du compte, puis les correspondances locales sont effacées pour qu'un autre compte sur l'appareil ne les hérite pas. Un verrou sérialise synchronisation et nettoyage ; `beginSignOut`/`endSignOut` bloquent toute synchronisation concurrente ou en attente pendant la déconnexion, et le budget total du nettoyage est plafonné à 8 s (5 s max par requête) pour ne pas bloquer la déconnexion hors ligne. Les règles Firestore sont vérifiées par l'émulateur (`firebase-tools@13.35.1` dans la CI).

## 9. Proxy (`AUTOFLIP_PROXY_URL`)

Le proxy est configuré une seule fois et appliqué **à tous les adaptateurs** : ils partagent tous le même `HttpFetcher`, qui construit un unique client `httpx.AsyncClient(proxy=...)`. Aucun adaptateur ne crée son propre client HTTP.

- Format accepté : `http://[user:password@]host:port` ou `https://...` (http/https uniquement ; `socks5://` nécessiterait `httpx[socks]`, non installé). Sans schéma, `http://` est ajouté. **L'URL est validée et normalisée au démarrage** (`Settings`) : une URL invalide fait échouer le démarrage avec un message clair.
- Les identifiants doivent être encodés URL (`@`, `:`, `/` dans le mot de passe). Ne commitez jamais l'URL si elle contient des identifiants.
- Le proxy ne change pas le comportement `robots.txt`, le rate limiting, le soft mode ni la détection de challenge. Il est destiné à un abonnement proxy conforme/autorisé (résidentiel ou datacenter), pas à contourner un blocage.
- `/health` expose seulement `proxy_configured: true/false`, jamais l'URL ni les identifiants.
- Vérifier le proxy seul : `curl -x "$AUTOFLIP_PROXY_URL" https://www.2dehands.be/l/auto-s/` (adapter selon votre fournisseur).

Exemples (remplacez les placeholders par les valeurs de votre tableau de bord fournisseur ; les ports/endpoints peuvent évoluer, vérifiez-les) :

```bash
# Bright Data (proxy résidentiel / zone)
AUTOFLIP_PROXY_URL="http://brd-customer-<ID>-zone-<ZONE>:<PASSWORD>@brd.superproxy.io:33335"

# Oxylabs (residential)
AUTOFLIP_PROXY_URL="http://<USERNAME>:<PASSWORD>@pr.oxylabs.io:7777"

# IPRoyal (residential)
AUTOFLIP_PROXY_URL="http://<USERNAME>:<PASSWORD>@geo.iproyal.com:12321"
```

Si votre mot de passe contient des caractères spéciaux, encodez-le : `python -c "import urllib.parse; print(urllib.parse.quote('mot de passe', safe=''))"`. Pour un proxy par pays, utilisez l'endpoint ou le paramètre de session fourni par votre fournisseur.

---

## 10. Configuration (`AUTOFLIP_*`)

Voir [`.env.example`](.env.example) pour la liste complète. Les valeurs numériques, le niveau de log et l'URL de proxy sont validés au démarrage.

| Variable | Défaut | Description |
|---|---|---|
| `AUTOFLIP_API_KEY` | vide | Clé `X-API-Key` obligatoire en production ; vide = toutes les routes `/v1/*` en 401 |
| `AUTOFLIP_DEV_MODE` | `false` | `true` = mode développement explicite (sans clé) ; jamais en production |
| `ENVIRONMENT` / `AUTOFLIP_ENVIRONMENT` | `production` | `development` (ou `dev`) active le mode développement |
| `AUTOFLIP_CORS_ORIGINS` | vide | Origines CORS autorisées (liste séparée par des virgules) ; vide = aucune |
| `AUTOFLIP_ADMIN_TOKEN` | vide | Exigé par `POST /v1/scrape` (en-tête `X-Admin-Token`) ; vide = route fermée |
| `AUTOFLIP_API_RATE_LIMIT_PER_MINUTE` | `120` | Appels par minute et par client (`0` = sans limite) |
| `AUTOFLIP_TRUST_FORWARDED_FOR` | `false` | Lit l'adresse du client dans `X-Forwarded-For` (derrière Render) |
| `AUTOFLIP_CLIENT_IP_HEADER` | vide | En-tête où le proxy écrit l'adresse du client (`Fly-Client-IP` sur Fly.io, où la dernière adresse de `X-Forwarded-For` est celle de l'application) |
| `AUTOFLIP_LOG_LEVEL` | `INFO` | `DEBUG`/`INFO`/`WARNING`/`ERROR`/`CRITICAL` |
| `AUTOFLIP_LOG_JSON` | `false` | Logs JSON structurés |
| `AUTOFLIP_DATABASE_PATH` | `data/autoflip_scraper.db` | Base SQLite (Docker : `/data/autoflip_scraper.db`) |
| `AUTOFLIP_PROXY_URL` | vide | Proxy HTTP/HTTPS conforme appliqué à tous les adaptateurs |
| `AUTOFLIP_ROBOTS_ENFORCE` | `true` | Applique `robots.txt` (ne désactiver qu'avec autorisation écrite) |
| `AUTOFLIP_USER_AGENT` | `AutoFlipBot/1.0 (…)` | Identité utilisée pour `robots.txt` et requêtes sans rotation |
| `AUTOFLIP_ROTATE_USER_AGENTS` | `true` | Rotation de User-Agents navigateur |
| `AUTOFLIP_RATE_LIMIT_MULTIPLIER` | `1.0` | Multiplie tous les intervalles (0.05–100) |
| `AUTOFLIP_JITTER_SECONDS` | `1.5` | Délai aléatoire ajouté (0–60) |
| `AUTOFLIP_MAX_PAGES_PER_RUN` | `3` | Plafond de pages par source et par cycle (1–20) |
| `AUTOFLIP_HTTP_TIMEOUT_SECONDS` | `20` | Timeout HTTP (1–120) |
| `AUTOFLIP_HTTP_MAX_RETRIES` | `2` | Tentatives supplémentaires sur erreurs réseau / 5xx / 429/503 (0–5) |
| `AUTOFLIP_RETRY_BASE_DELAY_SECONDS` | `1.5` | Base du backoff exponentiel (0–60) |
| `AUTOFLIP_SOFT_*` | voir `.env.example` | Seuils et durées du mode soft (persistés) |
| `AUTOFLIP_SCHEDULER_ENABLED` | `false` | Active la boucle périodique dans l'API |
| `AUTOFLIP_SCHEDULER_INTERVAL_MINUTES` | `15` | Intervalle par défaut du scheduler (1–1440) |
| `AUTOFLIP_SCHEDULER_SOURCE_INTERVALS` | vide | Surcharges `source:minutes` séparées par des virgules |
| `AUTOFLIP_SCHEDULER_SOURCES` | vide | Sources planifiées (vide = toutes) |
| `AUTOFLIP_SCHEDULER_COUNTRIES` / `_QUERY` / `_MAX_PAGES` | vide / vide / `1` | Paramètres du scheduler |
| `AUTOFLIP_SCHEDULER_NEWEST_FIRST` | `true` | 2ememain et Marktplaats : ne suivre que les dernières annonces (voir §8) |
| `AUTOFLIP_ALERT_RULES_FIRESTORE_ENABLED` | `false` | Garde les règles d'alerte dans Firestore (hébergeur sans disque persistant) |
| `AUTOFLIP_ALERT_RULES_COLLECTION` | `server_alert_rules` | Collection Firestore des règles |
| `AUTOFLIP_ALERT_WEBHOOK_TIMEOUT_SECONDS` | `5` | Timeout des webhooks d'alerte (1–30) |
| `AUTOFLIP_FIREBASE_CREDENTIALS_FILE` | vide | Chemin du service account JSON (fallback `GOOGLE_APPLICATION_CREDENTIALS`) |
| `AUTOFLIP_FIREBASE_CREDENTIALS_JSON` | vide | Service account JSON inline (secret, masqué dans les logs/repr) |
| `AUTOFLIP_FIREBASE_PROJECT_ID` | vide | Projet Firebase (FCM, Firestore, `aud`/`iss` et JWKS des jetons ID) ; sinon lu dans le service account |
| `AUTOFLIP_FIRESTORE_SYNC_ENABLED` | `false` | Active le miroir Firestore REST après scrape |
| `AUTOFLIP_FIRESTORE_DATABASE_ID` | `(default)` | Base Firestore, la même que celle de l'application |
| `AUTOFLIP_FIRESTORE_COLLECTION` | `autoflip_listings` | Collection Firestore cible (`[A-Za-z0-9_-]{1,100}`) |
| `AUTOFLIP_PLAN_ENFORCEMENT_ENABLED` | `true` | Réserve les alertes serveur aux plans Pro/Business ou essai actif et exige un jeton Firebase ID (`Authorization: Bearer`) sur `POST`/`PATCH`/`DELETE /v1/alerts` (propriétaire obligatoire sur `PATCH`/`DELETE`) |
| `AUTOFLIP_ENTITLEMENT_CACHE_SECONDS` | `60` | Durée du cache du plan côté backend (0–3600) |
| `AUTOFLIP_TRIAL_DAYS` | `14` | Jours de Pro offerts, une fois par adresse e-mail confirmée (`0` = aucun) |
| `AUTOFLIP_TRIALS_RUN_UNTIL` | vide | Aucun essai ne s'arrête avant cette date (`AAAA-MM-JJ`). Vide = Pro n'est pas en vente, aucun essai ne s'arrête. À l'ouverture : une date à au moins 7 jours |
| `AUTOFLIP_ALERT_RULES_PER_USER` | `20` | Alertes actives par compte (`409 alert_limit_reached` au-delà) |
| `AUTOFLIP_ALERT_RULES_TRIAL_CAP` | `300` | Total à partir duquel les comptes en essai ne peuvent plus en ajouter (`409 alert_server_full`) ; les abonnés ne sont jamais bloqués |
| `AUTOFLIP_STRIPE_*`, `AUTOFLIP_SALES_OPEN`, `AUTOFLIP_SELLER_DETAILS`, `AUTOFLIP_SMTP_URL`, `AUTOFLIP_MAIL_FROM`, `AUTOFLIP_PUBLIC_BASE_URL` | vide / `false` | Paiements (voir « Paiements Stripe ») |
| `AUTOFLIP_APIFY_*` | voir `.env.example` | Facebook par Apify (voir la fin de ce document) |
| `AUTOFLIP_FOLLOWED_CHECK_MINUTES` | `180` | Délai entre deux lectures d'une annonce suivie (15–10080) |
| `AUTOFLIP_AI_ENABLED` | `false` | Ouvre les analyses IA (voir « Analyses IA ») |
| `AUTOFLIP_GEMINI_API_KEY` | vide | Clé Gemini (secret) ; vide = compte de service Firebase |
| `AUTOFLIP_AI_FREE_DAILY_LIMIT` / `AUTOFLIP_AI_PRO_DAILY_LIMIT` | `2` / `100` | Analyses par jour et par compte |
| `AUTOFLIP_AI_FREE_DAILY_AUDITS` / `AUTOFLIP_AI_PRO_DAILY_AUDITS` | `20` / `200` | Contrôles qualité des résultats, par jour et par compte |
| `AUTOFLIP_AI_FREE_DAILY_BUDGET_USD` | `1.0` | Dépense maximale par jour pour toutes les analyses gratuites |
| `AUTOFLIP_AI_REQUESTS_PER_MINUTE` | `10` | Appels IA par minute et par compte |
| `PORT` | `8000` (Docker) | Port d'écoute uvicorn, supporté pour Railway/Render |

---

## 11. Ajouter un adaptateur

1. Créer `app/sources/<nom>.py` avec une classe héritant de `SourceAdapter` (`app/sources/base.py`) :
   - attributs `name`, `countries`, `default_country`, `min_interval_seconds`, `site_url`, `category`, `availability` (`active` ou `robots_restricted`), `access_note` ;
   - `build_search_url(country, page)` retourne l'URL publique de recherche (ne générer que des URLs autorisées par `robots.txt`) ;
   - `parse_search_page(html, url, country)` retourne `ParseResult(listings=[...], has_next=bool)` en construisant des `Listing` (Pydantic valide `country`, calcule `canonical_url`, `dedup_hash`, `images` et `image_url`).
2. Utiliser les helpers de `app/core/normalize.py` : `clean_text`, `absolute_url`, `parse_price`, `parse_mileage_km`, `parse_year`, `canonical_fuel`, `canonical_gearbox`, `parse_power_hp`, `parse_small_count`, `parse_equipment`, `derive_version`, `unique_strings`, `next_data`, `json_ld_nodes`.
3. Renseigner les champs Android : `version`, `power_hp`, `doors`, `seats`, `equipment`, `images` (galerie complète), `extra` (données brutes/spécifiques à la source). Ne définir ni `canonical_url`, ni `dedup_hash`, ni `image_url` si `images` est fourni : le modèle les complète.
4. Enregistrer l'adaptateur dans `app/sources/registry.py` (et ses alias éventuels). Le proxy, `robots.txt`, le rate limiting et le soft mode sont appliqués automatiquement via `HttpFetcher`.
5. Ajouter une fixture HTML dans `tests/fixtures/` et des tests dans `tests/test_sources.py` (champs clés, galerie, `extra`, pagination, page vide/challenge), puis lancer `pytest`.
6. Documenter la source dans le tableau §2 et vérifier `robots.txt` + les conditions d'utilisation avant toute activation. Si `robots.txt` interdit la pagination ou les pages de recherche, ne générer que les URLs autorisées et mettre `has_next=False` le cas échéant (exemple : AutoTrack).

Exemples existants : `viabovag.py` (cartes HTML + pagination par chemin), `autotrack.py` (JSON-LD `ItemList`, page unique), `classifieds.py` (`__NEXT_DATA__`), `vroom.py` (HTML).

---

## 12. Tests et limites connues

- **Les tests pytest** couvrent les parseurs et fixtures (dont viaBOVAG, AutoTrack, AutoScout24, Mobile.de, Classifieds, Vroom ; y compris rejet des annonces sans URL de détail et URLs de recherche non fusionnables), la normalisation (dont `updated_since`), `robots.txt`, le mode soft (dont restauration SQLite), le rate limiting (dont persistance), HTTP/retry/challenge, la validation et le passage du proxy, le repository (dédup URL + hash + cas limites pays/signaux manquants, fusion, migration v1, pagination des runs, métriques, `ping`), le service, le scheduler (intervalles par source, sélection des sources dues, `run_once`, `run_due`), le logging JSON, l'API (auth production, mode dev, santé, `/listings`, filtres/tri/pagination, `/latest`, `/search`, `/runs`, `/stats`, `/sources`, CRUD alertes/événements), les alertes (matching, webhook, FCM HTTP v1, échecs partiels, dédoublonnage, absence de credentials), la synchronisation Firestore REST (encodage, miroir au scrape, désactivation des annonces disparues et miroir de `isActive: false`, échecs, backfill CLI), les alias de sources, la validation de configuration Firebase, le service d'entitlements (lecture Firestore REST, essai, cache, fail closed, encodage de l'uid), le contrôle du plan sur `POST /v1/alerts` et au moment de l'envoi, la migration `user_id` des règles existantes, la vérification des jetons Firebase ID (JWKS simulé, signature, `kid`, cache/rotation/throttle, `aud`/`iss`, `exp`/`iat`/`auth_time`, `sub`, formats de JWKS liste et dict, panne JWKS en 503) et la matrice d'autorisation `/v1/alerts` (jeton absent/invalide, Gratuit/Pro, usurpation de `userId`, alias camelCase `userId`, non-propriétaire, réattribution interdite en mode legacy et via `userId`, règle sans propriétaire non récupérable, lecture des règles et événements limitée au propriétaire, `DELETE` avec jeton et propriétaire, suppression par le propriétaire downgrade, id inconnu authentifié d'abord, `DELETE` et lectures par clé API seule en mode legacy).
- **Render / Railway / VPS** : solutions de rechange décrites plus haut, non utilisées. L'image Docker est construite à chaque push par la CI.
- **AutoScout24 / Mobile.de** : nécessitent une autorisation écrite ou une API partenaire ; un proxy seul ne les active pas car `robots.txt` interdit les pages de recherche.
- **AutoTrack** : une seule page par cycle (30 annonces) car `robots.txt` interdit `/aanbod/*` et les query strings ; viaBOVAG permet la pagination par chemin `/pagina-N` (plafonnée par `AUTOFLIP_MAX_PAGES_PER_RUN`).
- **Gocar / Autovlan / Leboncoin / Wallapop / Gaspedaal** : non intégrés (403/Cloudflare, timeout ou robots.txt restrictif).
- SQLite convient à une v1 mono-instance ; pour plusieurs instances, migrer `Repository` vers PostgreSQL.
- Les notifications ont été vérifiées en réel le 24/12/2026 : envoyées par le serveur en ligne, reçues sur un téléphone. Le miroir Firestore (`autoflip_listings`) n'est pas activé sur ce serveur.
- Les parseurs peuvent casser si un site change son HTML ; les fixtures et tests servent de garde-fous, et une page sans résultat reste sans erreur.

## Facebook (Apify)

`facebook_marketplace` and `facebook_groups` use Apify actors (`apify~facebook-marketplace-scraper`,
`apify~facebook-groups-scraper`) instead of fetching Facebook directly. They stay `not_configured`
until `AUTOFLIP_APIFY_TOKEN` is set in the backend environment (never in the app). Groups also need
`AUTOFLIP_APIFY_GROUP_URLS` (public groups only). The scheduler skips them when unconfigured and runs
them at most every 6 hours, since every result is billed by Apify. Before each run the adapter
reads the Apify monthly usage and stops once `AUTOFLIP_APIFY_MONTHLY_BUDGET_USD` (default 4 $) or
the plan cap is reached. Only cars in the requested country, with a brand and a real price, are kept.

Without a hosted backend, `.github/workflows/facebook-sync.yml` runs the same scrape every 6 hours
on GitHub Actions and mirrors it to Firestore. It needs the repository secrets
`AUTOFLIP_APIFY_TOKEN` and `AUTOFLIP_FIREBASE_CREDENTIALS_JSON` (service account).
