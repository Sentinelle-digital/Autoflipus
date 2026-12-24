# AutoFlip Pro

Copilote d'achat-revente automobile pour les professionnels et semi-professionnels de l'import-export en **Belgique, Pays-Bas, Luxembourg, France, Allemagne et Espagne**.

AutoFlip Pro réunit le sourcing multi-marchés, l'analyse de rentabilité, la détection d'arnaques, la négociation, les formalités d'import et le suivi du stock dans une application Android native.

> **Statut :** développement actif. Le socle métier, les tests unitaires, l'APK debug et le backend de scraping (`backend/`) sont opérationnels. Les alertes serveur FCM et le miroir Firestore sont branchés côté backend et côté Android. La préparation à la monétisation (plans, quotas, compteurs d'usage, règles Firestore) est en place sans paiement réel (voir [MONETIZATION.md](MONETIZATION.md) et l'analyse de rentabilité [ECONOMIE.md](ECONOMIE.md)). Le paiement, le compte professionnel complet, la migration PostgreSQL et le déploiement effectif du backend restent à construire (voir [Roadmap](#roadmap)).

---

## Fonctionnalités principales

- **Sourcing multi-marchés** : recherche simultanée sur les marchés BE, NL, LU, FR, DE et ES. Portails directs, flux web et parsing de données structurées (JSON-LD, `__NEXT_DATA__`, HTML, RSS).
- **Tous types de véhicules** : voitures, utilitaires, motos, camions, camping-cars, remorques, bus et engins de chantier, avec mots-clés FR/NL/DE/ES.
- **Cartes recto-verso** : recto avec photo, prix et verdict ; verso avec description, provenance, points de contrôle et calcul de marge.
- **Analyse et rentabilité** : marge nette, scénarios prudent/réaliste/ambitieux, prix cible, plafond d'achat et frais d'import.
- **Plaque néerlandaise** : dans « Radar », contrôle gratuit d'une plaque au registre RDW (données ouvertes CC0) : kilométrage, APK, rappels, export.
- **Radar anti-arnaque** : score de risque déterministe, signaux d'alerte et checklist de vérification.
- **Import et réglementation** : formalités par pays, TVA/droits de douane hors UE, zones à faibles émissions (LEZ).
- **Négociation multilingue** : génération de messages FR/NL pour le vendeur.
- **Stock et CRM** : étapes de vente, dépenses, transactions, documents, notes, portefeuille et registre exportable en CSV.
- **Suppression de compte** : dans « Compte », efface l'abonnement, les alertes, les données et la connexion après confirmation.
- **Avis de nouvelle version** : l'app lit `version.json`, publié avec chaque APK, et propose la mise à jour (sauf version Play Store).
- **Sauvegarde JSON** : export complet et réimport avec contrôles de doublons et de taille.
- **Veille live** : alertes sur les nouvelles annonces, ajout automatique optionnel au stock, y compris via WorkManager en arrière-plan.
- **Alertes serveur (FCM)** : les recherches sauvegardées sont synchronisées vers le backend (`/v1/alerts`) avec le jeton FCM ; les nouvelles annonces scrapées arrivent en notification push, même app fermée.
- **Miroir Firestore** : quand un compte Google est connecté, les annonces collectées par le backend (`autoflip_listings`) sont lues et fusionnées dans le sourcing.
- **Veille groupes WhatsApp / Facebook** : partage Android ou collage d'annonces, découpage automatique, filtrage du bavardage, déduplication et import au stock. **Aucune connexion à un compte personnel, aucun bot secret et aucune lecture de messages privés.**
- **Deux modes de données** : stockage local sur l'appareil sans compte, ou compte cloud Google (Firebase Auth + Firestore).

---

## Stack technique

| Domaine | Technologies |
|---|---|
| Langage et UI | Kotlin 2.4, Jetpack Compose, Material 3 |
| Architecture | Data / Domain / UI, ViewModel, StateFlow, Flow |
| Backend mobile | Firebase Auth, Firestore, App Check, Firebase AI (Gemini) |
| Backend scraping | Python 3.12, FastAPI, SQLite, httpx, BeautifulSoup — voir [backend/README.md](backend/README.md) |
| Réseau et parsing | OkHttp, Retrofit, Moshi, kotlinx.serialization |
| Arrière-plan | WorkManager |
| Images | Coil |
| Build | Gradle 9.3.1, AGP 9.1.1, KSP |
| Android | `minSdk 24`, `targetSdk 36`, `compileSdk 36.1` |
| Tests | JUnit 4, Robolectric, Compose UI Test, émulateur Firebase pour les règles Firestore |

---

## Démarrage rapide

### Prérequis

- JDK 21
- Android SDK (plateforme 36.1, build-tools 36)
- Un fichier `app/google-services.json` pour Firebase (non versionné)
- Node.js 20+ uniquement pour tester les règles Firestore

### Configuration

1. **Firebase** : place ton fichier `app/google-services.json` dans `app/`. En CI, il est fourni par le secret GitHub `GOOGLE_SERVICES_JSON`.
2. **Variables d'environnement** : copie `.env.example` vers `.env` et renseigne si besoin `AUTOFLIP_BACKEND_URL` et `AUTOFLIP_API_KEY` (alertes serveur FCM ; laisser vide pour désactiver). En CI, ces deux valeurs viennent des secrets GitHub. Les clés Gemini ne sont pas stockées dans l'application (Firebase AI Logic + App Check). L'IA est coupée par défaut ; `FLIPUS_AI=on` au moment du build la rallume (voir [MONETIZATION.md](MONETIZATION.md)).
3. **Signature release** : les builds release utilisent `KEYSTORE_PATH`, `STORE_PASSWORD` et `KEY_PASSWORD` (alias `upload`). En CI, la clé vient des secrets GitHub `KEYSTORE_BASE64` (fichier `.jks` encodé en base64) et `KEYSTORE_PASSWORD` ; sans eux, la CI publie un build debug. Ne versionne jamais la clé, et garde une copie : sans elle, plus aucune mise à jour ne peut s'installer.

### Build et tests

```bash
# Tests unitaires + APK debug
./gradlew testDebugUnitTest assembleDebug

# APK debug générée
app/build/outputs/apk/debug/app-debug.apk
```

Avec un SDK et un JDK installés hors du chemin par défaut :

```bash
JAVA_HOME=/chemin/vers/jdk-21 ANDROID_HOME=/chemin/vers/android-sdk \
  ./gradlew testDebugUnitTest assembleDebug --offline
```

### Règles Firestore

```bash
npm install --no-save firebase-tools@13.35.1 @firebase/rules-unit-testing firebase
npx firebase emulators:exec --only firestore --project demo-no-project \
  "node --test firestore.test.js"
```

### Installation sur émulateur ou appareil

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell monkey -p com.sentinelledigital.autoflip 1
```

---

## Architecture

```
app/src/main/java/com/sentinelledigital/autoflip/
├── MainActivity.kt              # Point d'entrée, App Check, partage Android
├── data/
│   ├── ai/                      # Service Firebase AI / Gemini, fallbacks, parsing de recherche et métriques
│   ├── alerts/                  # Recherches sauvegardées et alertes
│   ├── firebase/                # App Check, gestion d'erreurs Firestore
│   ├── groups/                  # Groupes et boîte de veille WhatsApp/Facebook
│   ├── marketplace/             # Planificateur de sources, fetchers et parsers
│   ├── monetization/            # Plan local/Firestore et compteurs d'usage
│   └── repository/              # AutoFlipDataSource, local JSON, Firestore, sauvegarde
├── domain/
│   ├── engine/                  # Moteurs métier (marge, arnaque, import, stock, veille…)
│   ├── marketplace/             # Catalogue, catégories et filtres de sourcing
│   ├── monetization/            # Plans, limites, entitlements et décisions de quota
│   └── model/                   # Modèles métier
├── notifications/               # Notifications d'offres
├── ui/
│   ├── auth/                    # Écran de connexion
│   ├── components/              # Verre/aurora, cartes recto-verso, composants terminal
│   ├── screens/                 # Accueil, sourcing, stock, profil, analyse, marché…
│   ├── theme/                   # Palette « Mojito Night », typographie
│   └── viewmodel/               # AutoFlipViewModel
└── worker/                      # Veille live en arrière-plan
```

**Flux principal :** l'UI Compose observe `AutoFlipViewModel`. Le ViewModel appelle les moteurs du domaine et écrit via `AutoFlipDataSource`, implémenté soit par `LocalAutoFlipDataSource` (fichier JSON local), soit par `AutoFlipRepository` (Firestore). La recherche web passe par `LiveMarketplaceSourcePlanner` et `LiveMarketplaceFetcher`, puis les résultats sont filtrés, dédupliqués, annotés (score commercial et anti-arnaque) et affichés.

**Tests :** `app/src/test` contient les tests unitaires et Robolectric. Les règles Firestore sont testées séparément avec l'émulateur Firebase.

**Conventions :** le code utilise l'anglais pour les identifiants techniques (classes, fonctions, champs) et le français pour les textes affichés, les commentaires métier et les messages d'erreur. Les règles métier chiffrées vivent dans les moteurs du domaine (`domain/engine`, `domain/marketplace`, `domain/monetization`), pas dans les écrans. Les classes publiques importantes sont documentées en KDoc ; les points d'intégration futurs sont marqués `TODO(metrics)`.

---

## Sources de données et limites légales

- Les portails sont interrogés via leurs pages publiques ou leurs données structurées. Certains marchés (Leboncoin, Wallapop, Milanuncios, Coches.net) peuvent répondre `403` depuis un serveur ou un réseau donné. Leur extraction est testée sur fixtures, pas garantie en direct.
- Le parsing de sites tiers est fragile par nature : un changement de HTML ou d'API peut casser une source. Chaque source doit rester isolée et testable.
- **WhatsApp / Facebook :** l'application ne se connecte pas à un compte personnel, n'utilise pas de QR, de bot secret ou de scraping de groupes privés. L'utilisateur partage ou colle une annonce. Cette approche respecte les conditions d'utilisation et la vie privée.
- Les requêtes de recherche et les annonces analysées sont envoyées aux portails publics interrogés, à Firebase et au fournisseur IA configuré.

---

## Sécurité et données

- Règles Firestore strictes : chaque utilisateur ne peut lire et écrire que ses propres documents.
- App Check configuré au démarrage avant l'initialisation de l'UI ou du ViewModel.
- Les e-mails, jetons et secrets ne doivent pas être journalisés ni exportés.
- La sauvegarde JSON ne contient aucune crédential d'authentification et les imports sont plafonnés.
- `allowBackup="false"` dans le manifeste ; les données locales restent sur l'appareil.

---

## Package et identité

- Namespace Kotlin / Gradle : `com.sentinelledigital.autoflip`
- `applicationId` : `com.sentinelledigital.autoflip`

La migration depuis `com.example` et `com.aistudio.autoflip.bxde7k` est faite. Un changement d'`applicationId` crée une nouvelle application pour Android et Google Play : les installations de l'ancien package ne reçoivent pas cette mise à jour. Avant de distribuer, enregistre l'application dans Firebase avec les empreintes SHA-1/SHA-256, puis régénère `app/google-services.json` (ou mets à jour le secret CI `GOOGLE_SERVICES_JSON`).

---

## Monétisation

L'application est prête pour un modèle freemium : plans Gratuit / Pro / Business, limites configurables dans `PlanCatalog`, Gratuit limité (5 recherches/jour, 10 résultats visibles, 2 analyses IA/jour, 1 recherche sauvegardée, 5 véhicules en stock), Pro 19,99 €/mois, Business 49,99 €/mois (annoncé « Bientôt »), alertes serveur réservées à Pro (contrôle côté backend via `AUTOFLIP_PLAN_ENFORCEMENT_ENABLED`), compteurs d'usage locaux ou Firestore, essai gratuit et lecture seule du plan côté client. Les Réglages affichent le plan, l'usage du jour et les offres et ouvrent la page de paiement Stripe (mode test pour l'instant). Le modèle économique, les features payantes, le schéma Firestore et le paiement (Stripe, règles du Play Store) sont détaillés dans [MONETIZATION.md](MONETIZATION.md), les coûts, prix recommandés, crédits et valeur de revente dans [ECONOMIE.md](ECONOMIE.md) ; l'avancement axe par axe est dans [CHECKLIST.md](CHECKLIST.md).

---

## Roadmap

### Fait

- Sourcing multi-marchés BE/NL/LU/FR/DE/ES et familles de véhicules étendues.
- Analyse de rentabilité, anti-arnaque, import/LEZ, négociation FR/NL.
- Stock, CRM, registre CSV, sauvegarde JSON complète et import.
- Veille live, veille groupes (partage/collage) et ajout automatique au stock.
- Refonte visuelle « Mojito Night » avec cartes recto-verso en verre animé.
- 125 tests unitaires Android, 230 tests backend et 7 tests de règles Firestore testés.
- Backend de scraping production-ready : FastAPI, 8 adaptateurs (dont viaBOVAG et AutoTrack), clé API obligatoire + mode dev explicite, Docker Compose + blueprint Render, CI GitHub Actions (tests + build Docker), proxy conforme validé, API Android paginée/filtrée (`/listings`, `/latest`, `/search`, `updated_since`), scheduler par source, logs JSON, healthchecks, déduplication URL + hash (hors pages de recherche), soft mode et rate limiting persistés, alertes serveur (webhook + FCM HTTP v1), miroir Firestore REST optionnel (désactivation des annonces disparues après un scrape complet), contrôle serveur du plan pour les alertes (Pro/Business ou essai) avec vérification du jeton Firebase ID (Bearer) sur `POST`, `PATCH`, `DELETE` et lecture des règles/événements limitée au propriétaire authentifié, propriétaire obligatoire et non réattribuable, alias `userId`/`user_id` accepté, 230 tests pytest.
- Android : réception des alertes FCM (`AutoFlipMessagingService`), synchronisation des recherches sauvegardées et du jeton FCM vers `/v1/alerts`, lecture du miroir Firestore `autoflip_listings` (règles : lecture réservée aux utilisateurs connectés).
- Monétisation : plans et limites dans `PlanCatalog`, quotas Gratuit (recherches, résultats, IA, stock), fonctions Pro/Business verrouillées avec écran d'offres, alertes serveur Pro contrôlées côté backend (création, modification, suppression et envoi, avec jeton Firebase et propriétaire), compteurs d'usage local/Firestore, entitlements en lecture seule, bloc « Plan & utilisation » et offres dans les Réglages, règles Firestore dédiées, documents [MONETIZATION.md](MONETIZATION.md) et [CHECKLIST.md](CHECKLIST.md).
- Architecture Android : `AutoFlipViewModel` ramené d'environ 1 310 à 998 lignes par extraction de `LiveMarketplaceController` (sourcing live, filtres, veille) et `MonetizationController` (plan, quota IA, usage).
- Qualité IA : 3 cas d'usage découpés (`ListingExtractionUseCase`, `NegotiationUseCase`, `LiveSearchUseCase`) derrière la façade `AutoFlipAiService` et l'interface `AiGateway`, helpers communs dans `AiCallSupport` (timeouts, repli, télémétrie), parsing de recherche live extrait dans `LiveSearchParser`, journal structuré et métriques d'appels dans `AiTelemetry`.

### À faire

- **Compte pro** : inscription par e-mail, vérification du statut professionnel, transfert local → cloud et restauration complète de la sauvegarde.
- **Monétisation (suite)** : ouverture du paiement Stripe en réel (mode test fait), multi-comptes Business, quota mensuel et contrôle serveur du quota IA (voir [MONETIZATION.md](MONETIZATION.md)).
- **Backend (suite)** : validation des alertes FCM et du miroir Firestore contre un vrai projet Firebase, migration PostgreSQL, déploiement effectif (Docker/Render/Railway) et sources protégées via API/flux ou autorisation partenaire (AutoScout24, Mobile.de, Gocar, Leboncoin).
- **Cote marché** : données de ventes réelles en complément des annonces.
- **Production** : tests sur téléphone réel, multi-utilisateur/équipe, version iOS ou web, RGPD/CGU, fiche et publication Play Store.

---

## Licence

À définir avant la distribution publique.
