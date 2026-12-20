# AutoFlip Pro — Backend de scraping

Service Python/FastAPI qui collecte des annonces automobiles **publiques** pour AutoFlip Pro (BE, FR, DE, NL, LU, ES), les normalise, les déduplique et les expose à l'application Android via une API REST.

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
│   │   ├── routes.py           # /v1/* : auth, listings, latest, search, runs, stats, scrape
│   │   └── serializers.py      # JSON Android (camelCase) + alias v1
│   ├── core/
│   │   ├── http.py             # Client HTTP poli : proxy, UA, retries, Retry-After, détection challenge
│   │   ├── proxy.py            # Validation/normalisation de AUTOFLIP_PROXY_URL
│   │   ├── logging.py          # Formatter JSON + configuration logging
│   │   ├── rate_limit.py       # Intervalle minimum + jitter par source, état persisté
│   │   ├── robots.py           # Parser robots.txt (groupes, wildcards, longest match) + cache
│   │   ├── soft_mode.py        # Circuit breaker par source (slow -> pause -> cooldown)
│   │   ├── normalize.py        # Prix, km, année, carburant, boîte, puissance, version, URL canonique, hash
│   │   └── errors.py           # RobotsDisallowed, SourcePaused, FetchBlocked, FetchFailed
│   ├── sources/
│   │   ├── base.py             # Contrat SourceAdapter (+ availability / access_note)
│   │   ├── autoscout24.py      # AutoScout24 BE/FR/DE/NL (__NEXT_DATA__) — robots_restricted
│   │   ├── classifieds.py      # 2dehands, 2ememain, Marktplaats (__NEXT_DATA__)
│   │   ├── mobilede.py         # Mobile.de (JSON-LD / données génériques) — robots_restricted
│   │   ├── vroom.py            # Vroom.be (cartes HTML)
│   │   ├── viabovag.py         # viaBOVAG.nl (cartes HTML + pagination /pagina-N)
│   │   ├── autotrack.py        # AutoTrack.nl (JSON-LD ItemList, page 1 uniquement)
│   │   └── registry.py         # Registre + alias (mobile.de, 2dehands.be, AS24, viabovag.nl…)
│   ├── services/
│   │   ├── scraper_service.py  # Orchestration : fetch -> parse -> filtre -> dédup -> DB + logs
│   │   └── scheduler.py        # Scheduler périodique par source (intervalles configurables)
│   └── storage/repository.py   # SQLite : listings, prix, runs, soft mode, rate limits, migrations
├── tests/                      # 62 tests pytest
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
# Docs interactives : http://127.0.0.1:8000/docs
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
```

Tests :

```bash
pytest
# ou dans l'environnement de développement Freebuff :
# cd backend && /tmp/autoflip-venv/bin/pytest -q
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
# {"status":"ok","version":"0.3.0","database":"ok","proxy_configured":false,"auth_mode":"api_key","scheduler_enabled":false,"sources_total":8}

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

### Render

Un blueprint est fourni à la racine du dépôt : [`render.yaml`](../render.yaml). Dans Render : **New → Blueprint**, sélectionner le dépôt, renseigner `AUTOFLIP_API_KEY` (et `AUTOFLIP_PROXY_URL` si utilisé), puis déployer. Le blueprint monte un disque persistant de 1 Go sur `/data` et pointe le healthcheck sur `/health`. Sans disque persistant (offre gratuite), SQLite est éphémère : à réserver aux tests.

### Railway

1. Créer un service depuis le dépôt GitHub, avec **Root Directory = `backend`** (Railway détecte le `Dockerfile`).
2. Variables : `AUTOFLIP_API_KEY`, `AUTOFLIP_DEV_MODE=false`, `ENVIRONMENT=production`, `AUTOFLIP_DATABASE_PATH=/data/autoflip_scraper.db`, `AUTOFLIP_ROBOTS_ENFORCE=true`, éventuellement `AUTOFLIP_PROXY_URL` et `AUTOFLIP_SCHEDULER_ENABLED=true`. Railway injecte `PORT`, déjà supporté par le conteneur.
3. Ajouter un volume monté sur `/data` pour conserver SQLite, puis exposer le domaine HTTPS généré.

### VPS

Cloner le dépôt, créer `backend/.env`, puis lancer `docker compose up -d --build` derrière un reverse proxy HTTPS (Caddy, Traefik ou Nginx). Sauvegarder le volume `autoflip_data` (ou le fichier SQLite) régulièrement.

> Remarque : dans l'environnement de développement Freebuff, le moteur Docker n'est pas installé ; la syntaxe YAML de `docker-compose.yml` et de `render.yaml` a été validée, mais `docker build` et `docker compose up` restent à exécuter sur votre machine ou votre CI.

---

## 5. Sécurité de l'API

- **Par défaut (production)** : toutes les routes `/v1/*` exigent `X-API-Key` valide. Sans clé, clé incorrecte, ou si `AUTOFLIP_API_KEY` est vide, la réponse est **401** (`WWW-Authenticate: ApiKey`). Seuls `/`, `/health` et `/health/ready` restent publics.
- **Mode développement explicite uniquement** : `AUTOFLIP_DEV_MODE=true` ou `ENVIRONMENT=development` (ou `AUTOFLIP_ENVIRONMENT=development`). Sans ces variables, le mode par défaut est la production. `AUTOFLIP_DEV_MODE=false` avec `ENVIRONMENT=development` reste en mode développement (la variable `ENVIRONMENT` est explicite).
- **Générer une clé** : `python -c "import secrets; print(secrets.token_urlsafe(32))"` (ou `openssl rand -hex 32`). Mettez-la dans `AUTOFLIP_API_KEY` dans `.env` (local/Docker) ou dans les secrets de votre hébergeur. Ne la mettez jamais dans le dépôt, les logs ou l'APK ; côté Android, injectez-la via un secret de build et envoyez l'en-tête `X-API-Key`.
- La comparaison de clé utilise `secrets.compare_digest`. La clé n'est jamais journalisée ni exposée dans `/health` ; les échecs d'authentification sont journalisés avec le chemin et la présence d'une clé, jamais sa valeur. `/health` indique seulement `auth_mode` (`api_key` ou `development`) et `proxy_configured` (booléen).
- En production, un démarrage sans clé est signalé par un avertissement dans les logs et toutes les routes `/v1/*` retournent 401 jusqu'à configuration d'une clé.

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
| POST | `/v1/scrape` | Lance un cycle manuel : `{"sources":["2dehands"],"countries":["BE"],"query":"","max_pages":1}` |
| GET | `/v1/scrape/runs` | Historique des cycles : `source`, `status`, `limit` (1–100), `offset`; réponse paginée (`runs`, `total`, `limit`, `offset`, `has_next`) |
| GET | `/v1/stats` | Compteurs annonces / runs, `last_successful_scrapes` par source + santé des sources |

### Filtres, tri et pagination de `/v1/listings` et `/v1/listings/search`

- `q` : recherche texte (titre, marque, modèle, version, description, carburant, boîte, localisation)
- `source` : répétable (`?source=2dehands&source=vroom`), alias acceptés (`2dehands.be`, `vroom.be`, `viabovag.nl`…)
- `country` : code ISO 2 lettres (`BE`, `NL`, `DE`…)
- `brand`, `model`, `fuel`, `gearbox`, `body_type` : égalité insensible à la casse
- `min_price`, `max_price` (≥ 0), `min_year`, `max_year` (1950–2039), `min_mileage_km`, `max_mileage_km` (≥ 0)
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
curl -X POST -H "X-API-Key: $API_KEY" -H "Content-Type: application/json" \
  -d '{"sources":["2dehands","viabovag"],"countries":["BE","NL"],"max_pages":1}' \
  "http://127.0.0.1:8000/v1/scrape"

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

Le scheduler s'active avec `AUTOFLIP_SCHEDULER_ENABLED=true` dans le processus API. Il tourne en arrière-plan, réveille toutes les 30 s et lance chaque source dont l'intervalle est écoulé :

- `AUTOFLIP_SCHEDULER_INTERVAL_MINUTES` : intervalle par défaut (1–1440, défaut 15).
- `AUTOFLIP_SCHEDULER_SOURCE_INTERVALS` : surcharges par source, format `2dehands:15,vroom:60,viabovag:30` (minutes, 1–1440). Format invalide = erreur de validation au démarrage.
- `AUTOFLIP_SCHEDULER_SOURCES` : sources à planifier (vide = tous les adaptateurs). Utiliser de préférence les sources actives (`2dehands,2ememain,marktplaats,vroom,viabovag,autotrack`).
- `AUTOFLIP_SCHEDULER_COUNTRIES`, `AUTOFLIP_SCHEDULER_QUERY`, `AUTOFLIP_SCHEDULER_MAX_PAGES` : paramètres communs.
- Une erreur sur une source n'arrête pas les autres ; le scheduler reste vivant après une exception.
- `POST /v1/scrape` reste disponible pour un scrape manuel immédiat. `/v1/sources` et `/v1/stats` exposent `last_successful_scrape` par source (dernier run `ok`), `last_run_status` et l'état soft mode.

---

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
| `AUTOFLIP_CORS_ORIGINS` | `*` | Origines CORS autorisées (liste séparée par des virgules) |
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

- **62 tests pytest** couvrent les parseurs et fixtures (dont viaBOVAG, AutoTrack, AutoScout24, Mobile.de, Classifieds, Vroom ; y compris rejet des annonces sans URL de détail et URLs de recherche non fusionnables), la normalisation, `robots.txt`, le mode soft (dont restauration SQLite), le rate limiting (dont persistance), HTTP/retry/challenge, la validation et le passage du proxy, le repository (dédup URL + hash + cas limites pays/signaux manquants, fusion, migration v1, pagination des runs, métriques, `ping`), le service, le scheduler (intervalles par source, sélection des sources dues, `run_once`, `run_due`), le logging JSON, l'API (auth production, mode dev, santé, `/listings`, filtres/tri/pagination, `/latest`, `/search`, `/runs`, `/stats`, `/sources`) et les alias de sources.
- **Docker / Render / Railway** : non exécutés dans l'environnement Freebuff (moteur Docker absent) ; les YAML de `docker-compose.yml` et `render.yaml` sont validés statiquement. À vérifier sur une machine avec Docker ou sur la plateforme cible.
- **AutoScout24 / Mobile.de** : nécessitent une autorisation écrite ou une API partenaire ; un proxy seul ne les active pas car `robots.txt` interdit les pages de recherche.
- **AutoTrack** : une seule page par cycle (30 annonces) car `robots.txt` interdit `/aanbod/*` et les query strings ; viaBOVAG permet la pagination par chemin `/pagina-N` (plafonnée par `AUTOFLIP_MAX_PAGES_PER_RUN`).
- **Gocar / Autovlan / Leboncoin / Wallapop / Gaspedaal** : non intégrés (403/Cloudflare, timeout ou robots.txt restrictif).
- SQLite convient à une v1 mono-instance ; pour plusieurs instances, migrer `Repository` vers PostgreSQL.
- Les alertes push et la synchronisation Firestore ne sont pas encore branchées.
- Les parseurs peuvent casser si un site change son HTML ; les fixtures et tests servent de garde-fous, et une page sans résultat reste sans erreur.
