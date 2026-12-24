# Monétisation d'AutoFlip Pro

Ce document décrit le modèle économique choisi et sa mise en œuvre. Le code correspondant vit dans :

- `domain/monetization/Monetization.kt` : plans, fonctionnalités, limites, décisions de quota.
- `data/monetization/MonetizationRepository.kt` : stockage local (SharedPreferences) et Firestore.
- `ui/viewmodel/AutoFlipViewModel.kt` : application du quota IA et états `entitlementState` / `usageTodayState`.
- `firestore.rules` : lecture seule du plan, compteurs d'usage validés.

---


## Grille appliquée dans l'app (décembre 2026)

| Plan | Prix | Inclus |
| --- | --- | --- |
| Gratuit | 0 € | 5 recherches manuelles/jour, 10 résultats visibles par recherche, 2 analyses IA/jour, 1 recherche sauvegardée, 5 véhicules en stock, agent qualité |
| Pro | **19,99 €/mois** | Recherches, résultats, analyses IA et négociation illimités ; veille auto en arrière-plan ; alertes serveur ; filtres vraies affaires / baisses de prix ; ajout auto au stock ; import groupé ; export complet ; stock illimité |
| Business (« Bientôt », pas encore vendu) | **49,99 €/mois** | Tout Pro + Facebook Marketplace et groupes publics (sources serveur Apify) + multi-comptes (annoncé, pas encore livré) |

Les limites vivent dans `PlanCatalog` et les fonctions payantes dans l'enum `Feature`
(`domain/monetization/Monetization.kt`). Le ViewModel bloque chaque fonction réservée via
`requireFeature` et affiche `PaywallDialog`, qui renvoie vers « Compte ». Le compteur de recherches
du jour est local à l'appareil et au compte (`DailyPrefsCounter`). Le paiement passe par
Stripe (section 5) : le plan est lu dans `users/{uid}/entitlements/current`, qui est
écrit uniquement côté serveur.

## 1. Modèle de monétisation recommandé

| Modèle | Avantages | Inconvénients | Verdict |
|---|---|---|---|
| **Freemium + abonnement** | Acquisition facile, revenus récurrents, valeur claire pour un pro | Nécessite un vrai écart Gratuit/Pro et de la rétention | **Retenu** |
| Abonnement seul (essai court) | Revenu prévisible, positionnement pro | Barrière à l'entrée forte pour un semi-pro | Non retenu comme porte d'entrée |
| Crédits IA (pay-per-use) | Adapté aux gros consommateurs d'IA | Complexité de facturation, revenus irréguliers | Option complémentaire (recharges IA) |
| Licence one-time + maintenance | Trésorerie immédiate | Revenus non récurrents, maintenance difficile à financer | Offre ponctuelle possible (licence à vie limitée) |

**Recommandation :** freemium avec un plan **Gratuit** utile (socle local, quelques analyses IA par jour) et deux abonnements :

- **Pro** (mensuel ou annuel) : analyses IA illimitées, alertes serveur FCM, recherches sauvegardées illimitées, export complet.
- **Business** : tout Pro + multi-comptes / équipe.
- **Crédits IA** en option pour les utilisateurs Gratuit qui veulent ponctuellement plus d'analyses, sans changer de plan.

Prix affichés dans l'application : Pro 19,99 €/mois ; Business 49,99 €/mois, affiché « Bientôt » tant que Facebook et le multi-comptes ne sont pas livrés ; packs de crédits IA 20 pour 4,99 € et 60 pour 11,99 €. **Essai offert** : 14 jours de Pro par compte, sans carte, donnés par le serveur (`POST /v1/account/trial`, `backend/app/services/trial.py`) une seule fois par adresse e-mail confirmée. Tant que Pro n'est pas en vente (`AUTOFLIP_TRIALS_RUN_UNTIL` vide), aucun essai ne s'arrête. Le jour de l'ouverture, y mettre une date à au moins 7 jours : l'appli l'annonce à chacun, puis repasse en Gratuit. Rien n'est jamais débité sans abonnement.

**En pause depuis le 24/12/2026** : l'appli ouvre sans IA, donc le serveur ne vend pas les packs de crédits (`AUTOFLIP_STRIPE_CREDITS_ENABLED`, voir `backend/README.md`).

**Analyse de rentabilité** : coûts, marges, point mort, prix recommandés (Pro 19,99 €/mois ou 149 €/an, offre de lancement 14,99 €/119 €, Business 49,99 €/mois), packs de crédits (20 pour 2,99 €, 60 pour 6,99 €, 100 pour 4,99 €) et valorisation de revente dans [ECONOMIE.md](ECONOMIE.md).

---

## 2. Fonctionnalités à valeur payante

Par ordre décroissant de valeur perçue pour un marchand :

1. **Alertes serveur FCM** : être prévenu d'une nouvelle annonce même app fermée (serveur dédié, coût récurrent). Plan Pro.
2. **Analyses IA illimitées** : analyse d'annonce et messages de négociation FR/NL. Plan Pro (quota quotidien en Gratuit).
3. **Recherches sauvegardées illimitées** : au-delà de 3 en Gratuit. Plan Pro.
4. **Multi-comptes / équipe** : plusieurs utilisateurs, vendeurs ou appareils. Plan Business.
5. **Sauvegarde JSON complète et restauration** : conservée en Gratuit (sécurité des données), mais prête à être restreinte via `Feature.BACKUP_EXPORT`.
6. **Veille live multi-sources** : conservée en Gratuit pour l'acquisition, activable ou limitable plus tard via `Feature.LIVE_RADAR`.

Le socle local sans compte (stock, CRM, calcul de marge, anti-arnaque) reste gratuit : il crée l'habitude et alimente la conversion.

---

## 3. Structure technique

```
domain/monetization/
  PlanTier            FREE, PRO, BUSINESS (enum, stocké tel quel)
  Feature             liste des fonctions monétisables + plan minimum
  PlanLimits          maxAiAnalysesPerDay, maxSavedSearches, trialDays (0 = illimité)
  PlanCatalog         valeurs des plans + canUse(tier, feature) + limitsFor(tier)
  UserEntitlement     tier, trialEndsAtMs, updatedAtMs ; effectiveTier(now)
  UsageCounters       dayKey (UTC yyyy-MM-dd), aiAnalyses, negotiationDrafts, alertChecks
  EntitlementsEngine  todayKey, usageToday, checkAiAnalysis, recordAiAnalysis
data/monetization/
  MonetizationRepository          interface : currentEntitlement, todayUsage, recordAiAnalysis
  LocalMonetizationRepository     SharedPreferences (mode sans compte + cache hors ligne)
  FirestoreMonetizationRepository Firestore (compte Google connecté) + repli sur cache local
```

**Changer une limite** = modifier `PlanCatalog` (ou plus tard un document de configuration distant). Aucun écran ni moteur ne contient de nombre en dur.

**Appliquer une fonction** = appeler `PlanCatalog.canUse(tier, Feature.X)` (ou `EntitlementsEngine.checkAiAnalysis` pour les quotas). Le résultat porte un message français prêt pour un paywall doux.

**Branchement actuel :**

- `AutoFlipViewModel` reçoit un `MonetizationRepository` (`Local` sans compte, `Firestore` avec Google connecté + cache local).
- Avant chaque analyse IA ou génération de négociation, le ViewModel consulte le quota du jour (`EntitlementsEngine.checkAiAnalysis`) ; si la limite Gratuit est atteinte, il renvoie un message clair (« Limite du plan Gratuit atteinte : 2 analyses IA aujourd'hui. Passe à Pro… ») sans appeler l'IA.
- Chaque succès IA incrémente le compteur du jour (reset automatique à la date UTC suivante).
- **Recherches sauvegardées** : en Gratuit, la 4ᵉ recherche est refusée avec un message et le compteur `x/3` s'affiche (`EntitlementsEngine.checkSavedSearch`, `SavedSearchesSection`).
- **Alertes serveur (Pro)** : côté Android, le plan Gratuit ou le mode local supprime les règles distantes et n'en crée plus (`ServerAlertSync` envoie le jeton Firebase ID `Authorization: Bearer` sur `POST`, `PATCH` et `DELETE`, y compris pour les suppressions de nettoyage). Côté backend, `AUTOFLIP_PLAN_ENFORCEMENT_ENABLED=true` exige un jeton Firebase ID valide (`Authorization: Bearer`, signature RS256 vérifiée via les clés JWKS de Google, `exp`/`iat`/`auth_time`, `aud`/`iss` = projet Firebase) : l'uid vérifié `sub` devient le propriétaire de la règle et le `userId` du corps doit correspondre (sinon 403 `user_id_mismatch`). Le plan Pro/Business ou l'essai actif est lu pour cet uid (403 `plan_upgrade_required`), et la règle est ignorée à l'envoi si l'utilisateur est redescendu en Gratuit (`EntitlementService`, cache 60 s, cache négatif 30 s en cas d'erreur, fail closed). `PATCH /v1/alerts/{id}` vérifie en plus que l'appelant est le propriétaire (403 `not_alert_owner`) ; une règle possédée ne peut jamais changer de propriétaire, même en mode legacy (403 `owner_change_forbidden`), et une règle historique sans propriétaire ne peut être ni modifiée ni supprimée via l'API sous contrôle actif (403 `not_alert_owner`) : aucune récupération par devinette d'identifiant. Les lectures `GET /v1/alerts`, `GET /v1/alerts/{id}`, `GET /v1/alerts/{id}/events` et `GET /v1/alert-events` exigent le même jeton et ne renvoient que les règles et événements du propriétaire. `DELETE /v1/alerts/{id}` exige le même jeton Firebase et le propriétaire (401 sans jeton valide, 404 si la règle n'existe pas, 403 `not_alert_owner` pour un autre compte ou une règle sans propriétaire) ; la suppression n'est pas bloquée par le plan, donc un propriétaire redescendu en Gratuit peut supprimer sa propre règle. L'alias camelCase `userId` envoyé par Android est accepté comme `user_id` (envoyer les deux clés est refusé en 422). En cas de panne des clés JWKS de Google, la réponse est 503 `firebase_auth_unavailable` (pas 401). En mode legacy (`AUTOFLIP_PLAN_ENFORCEMENT_ENABLED=false`, dev uniquement), lectures et `DELETE` restent protégés par `X-API-Key` seule. Côté Android, la synchronisation des règles serveur est relancée au démarrage dès que le plan est chargé : un compte Pro garde ses règles, un compte Gratuit ou le mode local supprime les règles distantes avec le jeton du compte. À la déconnexion (`signOutUser`), `ServerAlertSync.deleteAllRemote` supprime les règles distantes avec le jeton Firebase **avant** `Firebase.auth.signOut()`, puis efface les correspondances locales pour qu'un autre compte sur l'appareil ne les hérite pas ; un verrou et un drapeau `beginSignOut`/`endSignOut` empêchent toute synchronisation concurrente de recréer une règle pendant ce nettoyage, et le budget total est plafonné à 8 s (5 s max par requête).
- **Réglages** : le bloc « Plan & utilisation » affiche le plan effectif, l'essai éventuel, l'usage IA du jour, le nombre de recherches sauvegardées et les offres Pro/Business. Les boutons d'achat ouvrent la page de paiement Stripe (section 5).
- `entitlementState` et `usageTodayState` exposent le plan et l'usage du jour dans le ViewModel.

---

## 4. Stockage et sécurité (Firestore)

| Chemin | Contenu | Écriture | Lecture |
|---|---|---|---|
| `users/{userId}/entitlements/current` | `plan`, `trialEndsAt`, `updatedAt` | **Interdite côté client** (backend de facturation / Admin SDK uniquement) | Propriétaire uniquement |
| `users/{userId}/usage/{yyyy-MM-dd}` | `userId`, `dayKey`, `aiAnalyses`, `negotiationDrafts`, `alertChecks`, `createdAt`, `updatedAt` | Propriétaire, création et incréments uniquement ; suppression interdite | Propriétaire uniquement |

- Les règles Firestore vérifient les clés, les types, les bornes (0 à 100 000) et imposent que les compteurs ne diminuent jamais ; `negotiationDrafts <= aiAnalyses`. La suppression d'un compteur du jour est interdite pour qu'un client ne puisse pas remettre son quota à zéro.
- Le client ne peut donc pas s'attribuer un plan Pro. Toute décision commerciale (abonnement, essai, remboursement) passe par le backend de facturation qui écrit `entitlements/current`. Si le document de plan est supprimé côté serveur, le client revient au plan Gratuit et efface son cache.
- **Mode sans compte :** le stockage local (`autoflip_monetization`) garde uniquement les compteurs du jour et renvoie toujours le plan Gratuit. Aucun plan cloud n'y est écrit, donc une déconnexion ne laisse jamais un plan Pro actif.
- **Cache cloud :** chaque compte connecté a son propre fichier de cache (`autoflip_monetization_cache_<userId>`), isolé des autres comptes et du mode local. Le plan en cache expire après 7 jours hors ligne ; au-delà, le plan Gratuit s'applique jusqu'à la prochaine lecture réseau. Les compteurs Firestore restent la référence en ligne.

---

## 5. Paiement

Stripe est branché côté serveur (routes, sécurité et mise en route : « Paiements Stripe » dans [backend/README.md](backend/README.md)) et dans « Compte » : l'application ouvre la page Stripe dans le navigateur, puis relit le plan au retour. Pour l'instant en **mode test** uniquement, réservé aux comptes de test.

**Crédits IA** : au-delà du quota gratuit du jour, une analyse réussie coûte un crédit, retiré par le serveur. Le compteur du jour ne bouge pas. Pas de date limite. Ils ne sont pas proposés aux forfaits payants, déjà illimités.

**IA coupée** : par défaut, l'application est construite sans IA (`BuildConfig.AI_ENABLED = false`). Aucun appel ne part vers Gemini, l'analyse d'une annonce se fait sur le téléphone, et aucun écran ne propose l'IA ni les crédits. Pour la rallumer : construire avec `FLIPUS_AI=on` (variable à ajouter à l'étape de build de `build-apk.yml`), puis remonter le quota Firebase AI Logic dans Google Cloud. L'API Gemini payante est obligatoire dès que l'application est ouverte au public en Europe.

**Google Play** : l'appli installée hors du Play Store peut vendre avec Stripe. Sur le Play Store, Google interdit d'envoyer l'utilisateur vers un autre paiement, sauf à rejoindre son programme « billing choice » (Espace économique européen) : Google Play Billing proposé à côté, API de Google intégrée, transactions déclarées sous 24 h, et 10 % de frais sur les abonnements. Construire la version Play Store avec `FLIPUS_STORE=play` masque les boutons d'achat ; un client Pro s'y connecte et garde son forfait (autorisé par Google : « consumption-only »).
Règles : [paiements](https://support.google.com/googleplay/android-developer/answer/10281818), [billing choice](https://support.google.com/googleplay/android-developer/answer/17161464).

**Avant l'ouverture** : « Réserver Pro » remplace « Choisir Pro ». Aucune carte, aucun engagement ; le vendeur est prévenu à chaque réservation, et ces personnes sont prévenues à l'ouverture.

**À l'ouverture** : l'essai devient un vrai abonnement avec carte, 14 jours gratuits puis 19,99 € par mois. La date du premier paiement est affichée avant de commander, au-dessus du bouton de Stripe et dans « Compte ». Rappel dans l'appli la semaine d'avant et par e-mail (Stripe). Un essai commencé sans carte ne devient jamais payant tout seul.

**Un seul interrupteur** : `AUTOFLIP_SALES_OPEN` dans `backend/fly.toml`, aujourd'hui `false`. Le serveur refuse d'ouvrir s'il manque les clés Stripe réelles, le numéro d'entreprise (BCE), l'envoi d'e-mails ou la date de fin des essais. Étapes : « Ouvrir la vente réelle » dans [backend/README.md](backend/README.md).

**Pages légales** : `/conditions-de-vente` (projet tant que la vente est fermée) et `/retractation` (bouton obligatoire en Belgique depuis le 14 août 2026), servies par le serveur et liées depuis « Compte ».

---

## 6. Ce que l'architecture permet déjà

- **Paywall doux** : messages de quota déjà renvoyés par le moteur, sans blocage du reste de l'application.
- **Écran d'upgrade** : bloc « Plan & utilisation » et liste des offres dans les Réglages.
- **Limites quotidiennes** : compteurs par date UTC et reset automatique ; ajouter une limite mensuelle = compléter `UsageCounters`/`PlanLimits` et un document mensuel `usage-mensuel/{yyyy-MM}` dans le même schéma.
- **Essai gratuit** : `UserEntitlement.trialEndsAtMs` accorde automatiquement le plan Pro tant que l'essai est actif, côté Android et côté backend.
- **Fonctions bloquables/déblocables** : analyses IA (5/jour) et recherches sauvegardées (3) sont limitées ; alertes serveur réservées à Pro côté Android et backend ; multi-comptes Business reste déclaré mais non implémenté.

---

## 7. Limites actuelles

- Paiement Stripe en mode test seulement ; Google Play Billing n'est pas intégré.
- Le quota IA appliqué côté client est un confort ; la protection forte viendra du backend de facturation et du backend scraping.
- Le multi-comptes / équipe (Business) n'est pas implémenté.
- Le quota IA reste contrôlé côté client : un utilisateur pourrait le contourner en réinstallant l'application ou en restant hors ligne. Un contrôle serveur demanderait de passer les appels IA par le backend.
- Pas de quota mensuel.
- Le contrôle serveur des alertes (`AUTOFLIP_PLAN_ENFORCEMENT_ENABLED`) est désactivé par défaut et testé avec un transport Firestore simulé et un vérificateur de jetons simulé ; la vérification JWKS réelle (clés Google, vrai jeton Firebase) reste à confirmer avec un vrai projet Firebase.
- La vérification du jeton Firebase ID exige que `AUTOFLIP_FIREBASE_PROJECT_ID` soit défini ou lisible dans le service account ; sans projet résolu, toute écriture d'alerte avec contrôle actif est refusée (401).
- En mode legacy (`AUTOFLIP_PLAN_ENFORCEMENT_ENABLED=false`), aucune écriture d'alerte n'exige de jeton Firebase : ce mode est réservé au développement. La production doit activer le contrôle.
- Déconnexion hors ligne : si `deleteAllRemote` échoue (réseau coupé, jeton indisponible), les correspondances locales sont quand même effacées mais la règle distante peut rester active jusqu'à rotation du jeton FCM ou intervention manuelle.
