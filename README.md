<p align="center">
  <a href="https://flipus.be"><img src="docs/flipus.jpg" alt="Flipus" width="720"></a>
</p>

# Flipus

**L'application Android pour acheter et revendre des véhicules d'occasion** en Belgique, aux Pays-Bas, au Luxembourg, en France, en Allemagne et en Espagne.

Une seule recherche, neuf pays : les six ci-dessus pour acheter et revendre, plus l'Italie, l'Autriche et le Portugal pour acheter. Flipus calcule ta marge, signale les annonces louches et te prévient quand une nouvelle annonce correspond à ta recherche.

**[Site web](https://flipus.be)** · **[Télécharger pour Android](https://flipus.be/telecharger)** · [Dernier APK](https://github.com/Sentinelle-digital/Autoflipus/releases/tag/latest-apk) · [Confidentialité](https://flipus.be/confidentialite)

> Anciennement « AutoFlip Pro ». L'ancien nom reste dans le code (package `com.sentinelledigital.autoflip`, variables `AUTOFLIP_*`).

## État au 25 décembre 2026

| Élément | État |
|---|---|
| Application Android | En ligne, téléchargement public et gratuit (Android 7 ou plus récent) |
| Site [flipus.be](https://flipus.be) | En ligne |
| Version web [app.flipus.be](https://app.flipus.be) | En ligne, même compte et même stock que le téléphone. Recherche en Belgique et aux Pays-Bas |
| Serveur d'alertes | En ligne sur Fly.io |
| Essai Pro | 14 jours offerts à chaque nouveau compte, sans carte. Tant que Pro n'est pas en vente, l'essai ne s'arrête pas |
| Vente de Pro | Codée et testable avec Stripe, **pas encore ouverte** : on peut réserver Pro dans l'application |
| IA | **Coupée** pour l'instant : les annonces sont analysées sur le téléphone, sans IA |
| Forfait Business, Facebook | Pas encore disponibles (« Bientôt ») |
| Google Play | Pas encore publié |

## Ce que fait l'application

**Trouver**
- Une seule recherche pour neuf pays : voitures, motos, utilitaires, camions, camping-cars et autres.
- Filtres de prix, année, kilométrage, carburant et boîte.
- Chaînes Telegram publiques ajoutées par l'utilisateur, et annonces partagées ou collées depuis WhatsApp et Facebook.
- Catalogue intégré : 164 marques, 2 459 modèles, 3 937 générations.

**Être prévenu**
- « M'alerter » enregistre la recherche avec tous ses filtres.
- Alertes envoyées par le serveur, même application fermée (Pro).
- Une seule notification par annonce, même si plusieurs recherches la trouvent.
- Veille en arrière-plan sur le téléphone, toutes les 15 minutes au mieux (Pro).

**Vérifier**
- Radar anti-arnaque : score de risque, signaux d'alerte et points à contrôler.
- Plaque néerlandaise : contrôle gratuit au registre officiel RDW (kilométrage, contrôle technique, rappels, export).
- Agent qualité : écarte les annonces hors sujet (pièces, recherches, locations).

**Calculer et négocier**
- Marge nette, prix cible, plafond d'achat et frais d'import.
- Formalités d'import et zones à faibles émissions.
- Message prêt à envoyer au vendeur, en français, néerlandais, allemand ou espagnol.
- Appli en français, ou en néerlandais si le téléphone est en néerlandais (réglable aussi dans Android > Applications > Flipus > Langue, à partir d'Android 13).

**Gérer**
- Stock, dépenses, documents, notes et étapes de vente, avec registre exportable en CSV.
- Compte e-mail ou Google, ou utilisation locale sans compte.
- Suppression du compte et de ses données depuis « Compte ».
- Avis dans l'application quand une nouvelle version est disponible.

## Forfaits

| | Gratuit | Pro | Business |
|---|---|---|---|
| Prix | 0 € | 19,99 € / mois (vente pas encore ouverte) | 49,99 € / mois (« Bientôt ») |
| Recherches lancées par jour | 5 | Illimitées | Illimitées |
| Résultats visibles par recherche | 10 | Illimités | Illimités |
| Recherches sauvegardées | 1 | Illimitées | Illimitées |
| Véhicules en stock | 5 | Illimités | Illimités |
| Veille et alertes même application fermée | Non | Oui | Oui |
| Import groupé, export complet | Non | Oui | Oui |
| Facebook Marketplace, plusieurs comptes | Non | Non | Prévu |

Détails : [MONETIZATION.md](MONETIZATION.md).

## D'où viennent les annonces

De sites d'annonces publics, dans les neuf pays. Un site qui refuse l'application est retiré, sans contourner son refus. Un site peut changer ses pages et cesser de répondre : l'état de chacun se voit dans « Sources actives », dans l'application. Flipus est indépendant de ces sites.

---

# Pour les développeurs

## Contenu du dépôt

| Dossier ou fichier | Rôle |
|---|---|
| `app/` | Application Android (Kotlin, Jetpack Compose) |
| `backend/` | Serveur d'alertes, de paiement et de comptes (Python, FastAPI) |
| `web/` | Version web, app.flipus.be (React, TypeScript) |
| `catalog/` | Catalogue de véhicules et script qui le génère |
| `firestore.rules`, `firestore.test.js` | Règles d'accès Firestore et leurs tests |
| `.github/workflows/` | Tests, publication de l'APK, déploiement du serveur |
| Branche [`site-flipus`](https://github.com/Sentinelle-digital/Autoflipus/tree/site-flipus/site) | Code du site flipus.be, dossier `site/` |

| Document | Sujet |
|---|---|
| [backend/README.md](backend/README.md) | Serveur : API, déploiement, configuration, paiements |
| [web/README.md](web/README.md) | Version web : fonctions, commandes, mode démo |
| [CHECKLIST.md](CHECKLIST.md) | Ce qui est fait et ce qui reste |
| [MONETIZATION.md](MONETIZATION.md) | Forfaits, essai, paiement et contrôles |
| [SECURITY.md](SECURITY.md) | Protections en place et risques connus |
| [docs/DESIGN_SYSTEM.md](docs/DESIGN_SYSTEM.md) | Couleurs, composants et écrans |
| [catalog/SCHEMA.md](catalog/SCHEMA.md) | Format du catalogue de véhicules |

## Technique

| Domaine | Technologies |
|---|---|
| Application | Kotlin 2.4, Jetpack Compose, Material 3, WorkManager, OkHttp |
| Android | `minSdk 24`, `targetSdk 36`, `compileSdk 36.1` |
| Compte et données | Firebase Auth, Firestore, Cloud Messaging, App Check |
| Serveur | Python 3.12, FastAPI, SQLite, httpx, sur Fly.io |
| Version web | React, Vite, TypeScript, sur Cloudflare Pages |
| Paiement | Stripe |
| Build | Gradle 9.3.1, AGP 9.1.1, JDK 21, GitHub Actions |

```
app/src/main/java/com/sentinelledigital/autoflip/
├── data/        # réseau, sites, stockage local, Firestore, alertes, paiement, plaque RDW
├── domain/      # règles métier sans Android : marge, arnaque, import, filtres, forfaits
├── ui/          # écrans Compose, composants, thème, ViewModel
├── notifications/
└── worker/      # veille en arrière-plan
```

L'interface observe `AutoFlipViewModel`, qui appelle les moteurs de `domain/` et enregistre via `AutoFlipDataSource` : fichier local chiffré sans compte, Firestore avec un compte. Les recherches partent du téléphone vers les sites. Le serveur sert aux alertes, à l'essai, aux paiements, à la suppression de compte et aux recherches de la version web.

Conventions : code en anglais, textes affichés en français, traduction néerlandaise dans `app/src/main/resources/i18n/nl.txt` (un test échoue s'il manque un texte d'écran), règles chiffrées dans `domain/` et jamais dans les écrans.

## Démarrer

Prérequis : JDK 21, Android SDK (plateforme 36.1) et un `app/google-services.json` de ton propre projet Firebase pour le compte et les notifications. Ne versionne pas ce fichier.

```bash
cp .env.example .env
# Clé de test propre à ta machine, jamais versionnée
keytool -genkeypair -keystore debug.keystore -storepass android -alias androiddebugkey -keypass android \
  -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

| Variable de build | Rôle |
|---|---|
| `AUTOFLIP_BACKEND_URL`, `AUTOFLIP_API_KEY` | Serveur d'alertes. Vide : fonctions serveur désactivées |
| `FLIPUS_AI=on` | Rallume l'IA (conditions dans [MONETIZATION.md](MONETIZATION.md)) |
| `FLIPUS_STORE=play` | Version Google Play : sans achat Stripe ni avis de mise à jour |
| `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` | Signature de la version publiée (alias `upload`) |

Le serveur se lance à part : voir [backend/README.md](backend/README.md).

## Tests

Au 25 décembre 2026 : 315 tests Android, 405 tests du serveur, 47 tests de la version web et 7 tests des règles Firestore.

Le téléphone et la version web calculent la marge chacun de leur côté : `app/src/test/resources/margin-cases.json` contient des cas communs, vérifiés des deux côtés.

```bash
./gradlew testDebugUnitTest
(cd backend && pip install -r requirements-dev.txt && pytest)
(cd web && npm ci && npm run lint && npm test)
npm install --no-save firebase-tools@13.35.1 @firebase/rules-unit-testing firebase
npx firebase emulators:exec --only firestore --project demo-no-project "node --test firestore.test.js"
```

## Publication

| Workflow | Déclenchement | Effet |
|---|---|---|
| Build AutoFlip Pro APK | Chaque push | Tests et APK. **Sur `main`, publie une nouvelle version** et l'annonce aux téléphones |
| Backend CI | Chaque push | Tests du serveur et image Docker |
| Web app checks | Changement dans `web/` | Tests et build de la version web, sans la publier |
| Play Store files | À la main | Captures et fichier pour Google Play |
| Deploy alert server | À la main | Met à jour le serveur Fly.io |
| Check alert server | À la main | Vérifie la lecture des sites depuis le serveur |
| Check account deletion | À la main | Vérifie la suppression avec un compte jetable |
| Facebook sync (Apify) | Toutes les 6 heures | Ne fait rien tant que les secrets Apify ne sont pas fournis |

Pour une modification sans effet sur l'application (documentation), mets `[skip ci]` dans le message du commit de fusion : aucune version n'est publiée.

La version publiée est signée avec une clé privée gardée dans les secrets GitHub. Sans cette clé, aucune mise à jour ne peut s'installer sur les téléphones : garde une copie hors de GitHub.

## Données et limites

- Seules des pages publiques sont lues. Aucun compte personnel, groupe privé ou message n'est consulté automatiquement.
- Le serveur respecte `robots.txt`.
- Chaque utilisateur n'accède qu'à ses propres données dans Firestore.
- Les calculs de marge et le score de risque sont des estimations : ils ne remplacent ni une visite du véhicule, ni un contrôle des papiers.

Signaler un problème de sécurité : voir [SECURITY.md](SECURITY.md).

## Licence

Aucune licence n'est accordée pour l'instant : le code est visible, mais tous les droits sont réservés.
