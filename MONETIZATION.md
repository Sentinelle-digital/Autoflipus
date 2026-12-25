# Forfaits et paiement de Flipus

Mise à jour : 24 décembre 2026. Le code correspondant :

- `domain/monetization/Monetization.kt` : forfaits, fonctions, limites et textes des offres.
- `data/monetization/` : lecture du forfait et des compteurs, essai, paiement.
- `ui/viewmodel/MonetizationController.kt` : application des limites.
- `backend/app/services/` : `trial.py`, `billing.py`, `sales.py`, `entitlements.py`.
- `firestore.rules` : forfait en lecture seule, compteurs validés.

## 1. Forfaits

| Forfait | Prix | Inclus |
| --- | --- | --- |
| Gratuit | 0 € | 5 recherches lancées par jour, 10 résultats visibles par recherche, 1 recherche sauvegardée, 5 véhicules en stock, agent qualité |
| Pro | **19,99 €/mois** | Recherches, résultats et stock illimités ; veille en arrière-plan ; alertes même application fermée ; filtres vraies affaires et baisses de prix ; ajout automatique au stock ; import groupé ; export complet |
| Business (« Bientôt ») | **49,99 €/mois** | Tout Pro, Facebook Marketplace et groupes publics, jusqu'à 3 comptes. Rien de cela n'est encore livré |

Quand l'IA est allumée, Gratuit donne 2 analyses par jour ; Pro donne les analyses et les messages de négociation sans limite.

**Essai offert** : 14 jours de Pro par compte, sans carte, donnés par le serveur (`POST /v1/account/trial`) une seule fois par adresse e-mail confirmée. Tant que Pro n'est pas en vente (`AUTOFLIP_TRIALS_RUN_UNTIL` vide), aucun essai ne s'arrête. À l'ouverture, une date à au moins 7 jours est annoncée à chacun, puis le compte repasse en Gratuit. Rien n'est jamais débité sans abonnement.

**Changer une limite** : modifier `PlanCatalog`. **Réserver une fonction** : ajouter une valeur à `Feature`, puis appeler `requireFeature`, qui affiche `PaywallDialog`. Aucun écran ne contient de limite en dur. Les prix sont dans `OfferCatalog` (application) et `OFFERS` (`billing.py`), à garder identiques.

## 2. Qui contrôle quoi

| Limite | Contrôle |
|---|---|
| Alertes du serveur | **Serveur** : jeton Firebase, propriétaire et forfait vérifiés à la création et à l'envoi |
| Forfait, essai, crédits | **Serveur** : l'application ne peut que les lire |
| Analyses IA par jour | **Serveur** : limite par compte (IA coupée pour l'instant) |
| Recherches par jour et résultats, version web | **Serveur** |
| Recherches par jour et résultats, téléphone | Application seulement |
| Stock, recherches sauvegardées | Application seulement |

Seules les recherches lancées par la personne comptent, pas la recherche automatique à l'ouverture. Le détail des contrôles d'alertes est dans [backend/README.md](backend/README.md), section 8 bis.

## 3. Stockage

| Chemin Firestore | Contenu | Écriture | Lecture |
|---|---|---|---|
| `users/{uid}/entitlements/current` | Forfait, fin d'essai, crédits, abonnement | Serveur uniquement | Propriétaire |
| `users/{uid}/usage/{aaaa-mm-jj}` | Compteurs du jour (date UTC) | Propriétaire, sans baisse ni suppression possible | Propriétaire |
| `trialGrants`, `proReservations`, `withdrawals`, `serverConfig` | Essais donnés, réservations, rétractations, réglages | Serveur uniquement | Serveur uniquement |

- Sans compte, le forfait est toujours Gratuit et les compteurs restent sur le téléphone.
- Avec un compte, le forfait est gardé 7 jours hors ligne, séparément pour chaque compte. Ensuite, Gratuit s'applique jusqu'à la prochaine connexion.

---

## 4. Paiement

Stripe est branché côté serveur (routes, sécurité et mise en route : « Paiements Stripe » dans [backend/README.md](backend/README.md)) et dans « Compte » : l'application ouvre la page Stripe dans le navigateur, puis relit le plan au retour. Pour l'instant en **mode test** uniquement, réservé aux comptes de test : la vente réelle est codée mais fermée.

**Crédits IA** (vente en pause, `AUTOFLIP_STRIPE_CREDITS_ENABLED`) : 20 pour 4,99 € et 60 pour 11,99 €. Au-delà du quota gratuit du jour, une analyse réussie coûte un crédit, retiré par le serveur. Le compteur du jour ne bouge pas. Pas de date limite. Ils ne sont pas proposés aux forfaits payants, déjà illimités.

**IA coupée** : par défaut, l'application est construite sans IA (`BuildConfig.AI_ENABLED = false`). L'analyse d'une annonce se fait sur le téléphone, et aucun écran ne propose l'IA ni les crédits. Le serveur la refuse aussi (`AUTOFLIP_AI_ENABLED=false`). Une fois rallumée, toutes les analyses passent par le serveur, qui les compte par compte et s'arrête au budget du jour : une application modifiée ne peut pas vider le crédit. Mise en route : « Analyses IA » dans [backend/README.md](backend/README.md). L'API Gemini payante est obligatoire dès que l'application est ouverte au public en Europe.

**Google Play** : l'appli installée hors du Play Store peut vendre avec Stripe. Sur le Play Store, Google interdit d'envoyer l'utilisateur vers un autre paiement, sauf à rejoindre son programme « billing choice » (Espace économique européen) : Google Play Billing proposé à côté, API de Google intégrée, transactions déclarées sous 24 h, et 10 % de frais sur les abonnements. Construire la version Play Store avec `FLIPUS_STORE=play` masque les boutons d'achat ; un client Pro s'y connecte et garde son forfait (autorisé par Google : « consumption-only »).
Règles : [paiements](https://support.google.com/googleplay/android-developer/answer/10281818), [billing choice](https://support.google.com/googleplay/android-developer/answer/17161464).

**Avant l'ouverture** : « Réserver Pro » remplace « Choisir Pro ». Aucune carte, aucun engagement ; le vendeur est prévenu à chaque réservation, et ces personnes sont prévenues à l'ouverture.

**À l'ouverture** : l'essai devient un vrai abonnement avec carte, 14 jours gratuits puis 19,99 € par mois. La date du premier paiement est affichée avant de commander, au-dessus du bouton de Stripe et dans « Compte ». Rappel dans l'appli la semaine d'avant et par e-mail (Stripe). Un essai commencé sans carte ne devient jamais payant tout seul.

**Un seul interrupteur** : `AUTOFLIP_SALES_OPEN` dans `backend/fly.toml`, aujourd'hui `false`. Le serveur refuse d'ouvrir s'il manque les clés Stripe réelles, le numéro d'entreprise (BCE), l'envoi d'e-mails ou la date de fin des essais. Étapes : « Ouvrir la vente réelle » dans [backend/README.md](backend/README.md).

**Pages légales** : `/conditions-de-vente` (projet tant que la vente est fermée) et `/retractation` (bouton obligatoire en Belgique depuis le 14 août 2026), servies par le serveur et liées depuis « Compte ».

## 5. Limites actuelles

- Google Play Billing n'est pas intégré.
- Pas d'offre annuelle ni de limite mensuelle.
- Business n'est pas livré : ni plusieurs comptes, ni Facebook.
- Une application modifiée peut contourner les limites contrôlées seulement par l'application.
- Déconnexion hors ligne : si la suppression des alertes sur le serveur échoue, elles peuvent rester actives un moment.
