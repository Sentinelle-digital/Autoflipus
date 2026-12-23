# Check-list des 9 axes — AutoFlip Pro

Mise à jour : 20 décembre 2026. Légende : `[x]` fait et vérifié par un test ou un contrôle, `[~]` partiel, `[ ]` à faire ou bloqué par un prérequis externe.

| Axe | Sujet | État global |
|---|---|---|
| 1 | Nettoyage & pro | Fait (relecture éditoriale non exhaustive) |
| 2 | Architecture & qualité | Partiel (ViewModel allégé, IA découpée en 3 cas d'usage ; audit duplication et KDoc restants) |
| 3 | Robustesse AI | Partiel (socle solide et cas d'usage séparés, quota IA non contrôlé côté serveur) |
| 4 | Live marketplace | Partiel (sources protégées et déploiement bloqués ; fixtures vérifiées, pas de base live) |
| 5 | UX Compose | Partiel (pas d'audit visuel complet ; offres affichées, paiement inactif) |
| 6 | Sécurité & données | Fait côté code ; validation réelle Firebase bloquée |
| 7 | Tests | Fait (hors tests sur appareil réel) |
| 8 | Documentation interne | Partiel (KDoc non exhaustif) |
| 9 | Monétisation | Partiel : architecture, quota IA, limite recherches et alertes serveur Pro faits ; paiement, multi-comptes et prix restent à faire |

---

## 1. Nettoyage & pro

- [x] Package renommé `com.sentinelledigital.autoflip`.
- [x] Assets AI Studio supprimés, `metadata.json` mis à jour.
- [x] `README.md` réécrit (architecture, marché, roadmap, monétisation, check-list).
- [x] Aucune trace `com.example` ni `aistudio` dans le code.
- [x] `firebase-blueprint.json` aligné sur les 6 marchés (BE, NL, LU, FR, DE, ES).
- [~] Textes et libellés : principaux écrans en français ; pas de relecture éditoriale exhaustive.

## 2. Architecture & qualité

- [x] Séparation `domain/` (moteurs purs), `data/` (stockage, réseau, IA), `ui/` (Compose, ViewModel).
- [x] Erreurs explicites : `Result`, `AiTaskState`, `StreamState`.
- [x] Parsing de la recherche live extrait de `AutoFlipAiService` vers `LiveSearchParser`.
- [x] Interface `AiGateway` pour les 3 cas d'usage IA ; `AutoFlipAiService` l'implémente, le ViewModel dépend de l'interface.
- [x] Conventions de nommage et de code documentées dans le README.
- [x] `AutoFlipAiService` découpé : façade de 50 lignes qui délègue aux 3 cas d'usage (`ListingExtractionUseCase` 182 lignes, `NegotiationUseCase` 127 lignes, `LiveSearchUseCase` 333 lignes) et aux helpers communs (`AiCallSupport` 107 lignes : timeouts, repli, erreurs transitoires, télémétrie) ; `AiGateway` et l'héritage des tests inchangés, suite Android verte.
- [~] `AutoFlipViewModel` : ramené d'environ 1 310 à 998 lignes ; le sourcing live (filtres, recherche, veille, nouvelles annonces) vit dans `LiveMarketplaceController` (400 lignes) et la monétisation (plan, quota IA, usage) dans `MonetizationController` (64 lignes). Le stock, le CRM, l'IA, la sauvegarde et les réglages restent dans le ViewModel.
- [ ] Audit de duplication restant sur les écrans et helpers.
- [x] Interfaces : `MonetizationRepository`, `AutoFlipDataSource`, `AiGateway`.

## 3. Robustesse AI

- [x] Modèle principal + modèle de repli, timeouts distincts.
- [x] Repli sur erreurs transitoires ; recherche live en repli sur toute erreur.
- [x] Parsing JSON défensif (bloc JSON, valeurs absentes ou invalides, bornes).
- [x] App Check initialisé côté Android ; erreurs d'authentification et de quota classées (auth avant timeout).
- [x] Journal structuré et métriques en mémoire via `AiTelemetry` (durée, repli, taux d'échec, causes), sans texte d'annonce ni secret.
- [x] Repli local sur l'extraction d'annonce (`ListingParserEngine`).
- [~] Quota IA vérifié côté client uniquement ; un contrôle serveur reste à faire (les appels IA vont directement de l'app à Firebase AI).
- [x] Séparation en cas d'usage/classes dédiées : `ListingExtractionUseCase`, `NegotiationUseCase`, `LiveSearchUseCase`, parsing extrait dans `LiveSearchParser`, interface `AiGateway`, façade `AutoFlipAiService`.
- [~] Envoi des métriques vers un backend d'observabilité : `TODO(metrics)`, agrégat local seulement.
- [ ] Validation réelle des appels IA, App Check et quotas avec un vrai projet Firebase.

## 4. Live marketplace

- [x] Backend de scraping multi-sources avec catalogue de sources.
- [x] Parsing défensif et rapports d'échec partiel par source.
- [x] Déduplication des annonces et désactivation des annonces obsolètes après scrape complet.
- [x] Retry/backoff et limitation de débit côté backend ; mode « soft » configurable.
- [x] Disjoncteur par source (`SoftModeController`) : ralentissement après échecs, pause avec cooldown, remise à zéro sur succès (comportement demi-ouvert), état et métriques par source exposés dans `/v1/stats` et `/v1/sources`.
- [x] Miroir Firestore `autoflip_listings` + lecture Android via `FirestoreListingReader` et fusion `BackendListingMerger`.
- [x] Exactitude des annonces sur fixtures : 13 annonces parsées sur 7 couples adaptateur/pays (AutoScout24 BE 2, 2dehands BE 2, Marktplaats NL 2, Mobile.de DE 1, Vroom BE 2, viaBOVAG NL 2, AutoTrack NL 2), 100 % des 11 champs clés remplis (id, url, titre, prix, marque, modèle, année, km, carburant, boîte, image), 0 doublon d'identifiant.
- [~] Compte réel d'annonces dans l'application : aucune base SQLite ni données live dans l'environnement de développement ; le nombre d'annonces réel dépend du scrape effectué sur ton serveur (visible via `GET /v1/stats` ou `python -m app.cli stats`).
- [x] Alertes serveur : recherche sauvegardée → push FCM / webhook, jeton FCM et `userId` synchronisés depuis Android.
- [x] Risques légaux et limites de scraping documentés.
- [ ] Sources protégées ou nécessitant un partenariat (AutoScout24, Mobile.de, Gocar, Leboncoin) : bloqué par accès/accords.
- [ ] Déploiement effectif du backend (Docker/Render/Railway) et migration PostgreSQL : infrastructure non faite.

## 5. UX Compose

- [x] Thème et composants principaux harmonisés.
- [x] États chargement / erreur / vide pour les flux principaux.
- [x] Analyse d'annonce : mode IA avec quota et repli local clair.
- [x] Fiche véhicule, marge, checklist anti-arnaque et négociation disponibles.
- [x] Bloc « Plan & utilisation » dans les Réglages : plan effectif, essai éventuel, analyses IA du jour, recherches sauvegardées, offres Pro/Business, bouton d'achat désactivé (« Paiement bientôt disponible »).
- [x] Compteur `x/3` et message de limite Gratuit dans « Recherches sauvegardées ».
- [~] Cohérence écran par écran : pas d'audit visuel complet ni de revue de tous les états limites ; les nouveaux blocs n'ont pas été vus sur appareil ou émulateur.
- [~] Écran d'upgrade : section offres présente dans les Réglages ; le parcours d'achat réel reste à brancher.

## 6. Sécurité & données

- [x] Règles Firestore par collection : propriétaire uniquement, validation des clés, types, bornes et timestamps.
- [x] Règles monétisation : plan en lecture seule, compteurs d'usage monotones et non supprimables.
- [x] Aucun secret dans le dépôt ; vérification des logs (pas de token, e-mail, mot de passe ni texte d'annonce).
- [x] App Check et Firebase Auth intégrés au code.
- [x] Validation des entrées et bornes côté moteurs et règles.
- [x] Backend : contrôle du plan sur `POST /v1/alerts` et `PATCH /v1/alerts/{id}` et à l'envoi des alertes (`AUTOFLIP_PLAN_ENFORCEMENT_ENABLED`), fail closed, `userId`/`user_id` validés (alias camelCase `userId` accepté, envoi des deux clés refusé en 422).
- [x] Alertes : vérification du jeton Firebase ID (`Authorization: Bearer`) via JWKS Google (RS256, `kid`, signature, `aud`, `iss`, `exp`, `iat`, `auth_time`, `sub`), cache des clés avec `Cache-Control: max-age`, rechargement forcé sur `kid` inconnu limité à 1 toutes les 30 s. Avec le contrôle du plan actif, l'uid vérifié devient propriétaire et un `userId` différent dans le corps est refusé (403 `user_id_mismatch`) : impossible d'emprunter le compte Pro d'un autre. Si les clés JWKS de Google sont indisponibles (panne réseau ou HTTP), la réponse est 503 `firebase_auth_unavailable` (pas 401).
- [x] Alertes : authentification vérifiée avant toute lecture de règle ou validation de corps ; `PATCH /v1/alerts/{id}` refuse un appelant non propriétaire (403 `not_alert_owner`), refuse toute règle sans propriétaire sous contrôle des plans (aucune récupération possible) et tout changement de propriétaire d'une règle possédée (403 `owner_change_forbidden`), même en mode legacy.
- [x] Alertes : `DELETE /v1/alerts/{id}` exige le jeton Firebase ID et le propriétaire (401 sans jeton valide, 404 si absente, 403 `not_alert_owner` pour un autre compte ou une règle sans propriétaire) ; suppression non bloquée par le plan (un propriétaire downgrade peut supprimer sa règle). En mode legacy, `DELETE` reste à clé API seule.
- [x] Alertes : avec le contrôle actif, `GET /v1/alerts`, `GET /v1/alerts/{id}`, `GET /v1/alerts/{id}/events` et `GET /v1/alert-events` exigent le jeton Firebase et ne renvoient que les règles et événements du propriétaire (401 sans jeton valide, 403 `not_alert_owner` pour une règle d'un autre compte ou sans propriétaire) ; en mode legacy, lecture à clé API seule.
- [x] Android : `ServerAlertSync` envoie le jeton Firebase ID (`Authorization: Bearer`) sur `POST`, `PATCH` et `DELETE` ; le jeton est aussi résolu pour les suppressions de nettoyage quand le plan bloque les alertes ; une correspondance locale est oubliée si le serveur répond 403.
- [x] Android : déconnexion (`signOutUser`) : `ServerAlertSync.deleteAllRemote` supprime les règles distantes avec le jeton Firebase avant `Firebase.auth.signOut()`, puis efface les correspondances locales (même en cas d'échec) pour qu'un autre compte sur l'appareil ne les hérite pas. Un verrou sérialise synchronisation et nettoyage ; `beginSignOut`/`endSignOut` bloquent toute synchronisation concurrente ou en attente pendant la déconnexion, et le nettoyage complet est plafonné à 8 s (5 s max par requête) pour ne pas bloquer la déconnexion hors ligne.
- [~] Validation réelle des règles, de FCM et de la vérification JWKS des jetons Firebase avec un vrai projet Firebase et `google-services.json` : bloquée sans projet.
- [~] Déconnexion hors ligne : si la suppression distante échoue, la règle serveur peut rester active (les correspondances locales sont effacées) jusqu'à rotation du jeton FCM ou intervention manuelle.
- [~] Mode legacy (`AUTOFLIP_PLAN_ENFORCEMENT_ENABLED=false`) : `POST`/`PATCH`/`DELETE /v1/alerts` restent sans jeton Firebase ; ce mode est réservé au développement, la production doit activer le contrôle.
- [~] Nettoyage des données locales à la déconnexion : à revérifier sur appareil réel.

## 7. Tests

- [x] 125 tests Android (JUnit + Robolectric) : monétisation, quota IA, quota recherches sauvegardées, cache par compte, télémétrie IA, parsing live, alertes serveur (suppression des règles quand le plan ne permet plus les alertes, `Authorization: Bearer` sur `POST`/`PATCH`/`DELETE`, jeton résolu une seule fois, jeton indisponible ou vide, `deleteAllRemote` avec jeton puis effacement des correspondances, échec serveur 403 suivi quand même de l'effacement de la correspondance locale, synchronisation ignorée entre `beginSignOut` et `endSignOut`, backend non configuré).
- [x] 230 tests backend `pytest` : scraping, alertes, Firestore, déduplication, désactivation, entitlements (lecture Firestore REST, essai, cache, fail closed, 403, downgrade, migration `user_id`), vérificateur de jetons Firebase (34 cas : signature, algorithmes, `kid`, JWKS liste/dict, cache, expiration, rotation, throttle, audience, émetteur, `iat`/`auth_time`, `sub`, panne JWKS en 503) et matrice d'autorisation `/v1/alerts` (114 cas : POST/PATCH/DELETE/GET, jeton absent/invalide/mauvais schéma, Gratuit/Pro, usurpation de `userId`, alias `userId`, non-propriétaire, réattribution dont camelCase, règle legacy sans propriétaire non récupérable, lecture limitée au propriétaire, suppression par le propriétaire downgrade, panne JWKS 503, mode legacy).
- [x] 7 tests de règles Firestore sur émulateur (dont entitlement en lecture seule et usage non supprimable).
- [x] CI GitHub Actions.
- [~] Tests instrumentés/E2E et vérification sur appareil physique : non couverts.

## 8. Documentation interne

- [x] README : architecture, conventions, monétisation, roadmap.
- [x] `MONETIZATION.md` : modèle économique, plans, stockage, sécurité, cache, contrôle serveur, authentification des alertes, TODO paiement.
- [x] `ECONOMIE.md` : coûts (IA, Firestore, Play, proxies), marges, point mort, prix recommandés, crédits/packs, scénarios et valeur de revente de l'application.
- [x] `CHECKLIST.md` : ce document.
- [x] `backend/README.md` et `backend/.env.example` : contrôle du plan, jeton Firebase `Bearer`, propriétaire des règles, nouvelles variables.
- [x] KDoc sur les classes clés : `AutoFlipAiService`, `ListingExtractionUseCase`, `NegotiationUseCase`, `LiveSearchUseCase`, `AiCallRunner`, `AutoFlipViewModel`, `LiveMarketplaceController`, `MonetizationController`, `AutoFlipDataSource`, moteurs principaux, `LiveSearchParser`, `AiTelemetry`, `AiGateway`, classes de monétisation.
- [~] KDoc sur toutes les classes et fonctions publiques : environ 129 classes internes/modèles sans KDoc, non exhaustif.
- [~] Documentation d'architecture dédiée (schémas de flux, décisions) : l'essentiel est dans le README, pas de document séparé.

## 9. Monétisation

- [x] Modèle recommandé et comparaison de 4 modèles dans `MONETIZATION.md`.
- [x] Fonctionnalités payantes listées avec plan minimum (`Feature`, `PlanCatalog`).
- [x] Architecture flexible : plans et limites dans `PlanCatalog`, décisions pures dans `EntitlementsEngine`, dépôts local et Firestore.
- [x] Stockage Firestore : `users/{uid}/entitlements/current` (lecture seule) et `users/{uid}/usage/{jour}` (incréments monotones, suppression interdite).
- [x] Quota IA Gratuit appliqué dans le ViewModel (2 analyses par jour, reset UTC) avec message français.
- [x] Fonctions Pro/Business verrouillées (veille auto, négociation IA, import groupé, export, filtres vraies affaires, Facebook en Business) avec écran d'offres.
- [x] Quotas Gratuit : 5 recherches/jour, 10 résultats visibles, 5 véhicules en stock.
- [x] Agent qualité : règles sur chaque annonce + audit IA d'un échantillon après chaque recherche + audit serveur.
- [x] Limite Gratuit de 1 recherche sauvegardée appliquée dans l'écran des recherches, avec compteur et message.
- [x] Alertes serveur réservées à Pro : côté Android (synchronisation relancée dès que le plan est chargé ; `ServerAlertSync` supprime les règles distantes si le plan ne le permet plus) et côté backend (`EntitlementService`, 403 sur `POST /v1/alerts` et `PATCH /v1/alerts/{id}`, règle ignorée à l'envoi après downgrade, cache négatif court en cas d'erreur).
- [x] Essai gratuit supporté (`trialEndsAtMs` actif → Pro côté Android et backend).
- [x] Cache cloud isolé par compte, expiration après 7 jours hors ligne ; mode local toujours Gratuit après déconnexion.
- [x] Règles Firestore et tests dédiés (plan non modifiable, compteur non supprimable).
- [x] Affichage du plan, de l'usage et des offres dans les Réglages.
- [x] Analyse économique de rentabilité rédigée dans `ECONOMIE.md` (coûts, marges, point mort, prix, crédits, packs, valeur de revente).
- [ ] Intégration paiement réelle (Google Play Billing, RevenueCat ou Stripe) : volontairement non codée (contrainte du prompt initial) et impossible à tester sans Play Console / clés.
- [ ] Backend de facturation écrivant le plan et la fin d'essai.
- [ ] Écran d'upgrade complet : le bouton d'achat est désactivé tant que le paiement n'est pas branché.
- [ ] Multi-comptes / équipe Business : déclaré, pas implémenté.
- [ ] Contrôle serveur du quota IA (empêcher le contournement par réinstallation ou mode hors ligne).
- [ ] Quota mensuel et crédits IA : non implémentés (modèle et prix proposés dans `ECONOMIE.md` : packs 20 crédits 2,99 €, 60 crédits 6,99 €, 100 crédits 4,99 €, plafond Pro raisonnable 100 analyses/jour).
- [ ] Prix définitifs validés : décision commerciale, aucun prix codé en dur.

---

## Reste bloqué par des prérequis externes (hors code)

- **Firebase réel** (`google-services.json`, projet Firebase) : valider FCM, App Check, règles Firestore, entitlements et miroir en production.
- **Play Console / RevenueCat / Stripe** : identifiants produits, clés, backend de facturation pour activer le paiement.
- **Déploiement** : serveur cible (Docker/Render/Railway/VPS) et base PostgreSQL pour le multi-instances.
- **Sources protégées** : autorisation écrite ou API partenaire pour AutoScout24, Mobile.de, Gocar, Leboncoin.
- **Décisions produit** : prix définitifs (recommandation dans `ECONOMIE.md`), offre multi-comptes, quota mensuel/crédits IA, CGU/RGPD.
- **Appareil réel** : vérification visuelle des nouveaux blocs Réglages/Recherches et tests instrumentés.
