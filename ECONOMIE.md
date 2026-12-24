# Analyse économique — AutoFlip Pro

Date : 20 décembre 2026. Auteur : analyse de développeur/fondateur, pas un conseil financier.
Les montants sont des **ordres de grandeur** ; les hypothèses sont marquées **[H]** et les prix publics vérifiés le 20/12/2026 sont sourcés en fin de document. Aucun chiffre de revenu n'est observé : l'application n'a pas encore de paiement ni d'utilisateurs payants.

---

> **Mise à jour décembre 2026 :** les prix appliqués dans l'app sont désormais **Pro 19,99 €/mois** et **Business 49,99 €/mois** (affiché « Bientôt », pas encore vendu), avec un Gratuit plus limité (voir la grille dans [MONETIZATION.md](MONETIZATION.md)). Le Gratuit décrit ci-dessous (5 analyses/jour, 3 recherches) date de l'ancienne grille.

## 1. Réponse courte

| Question | Réponse |
|---|---|
| Combien coûte l'infrastructure pour démarrer ? | **≈ 5 à 30 €/mois** (backend + domaine + Firebase dans les quotas gratuits), + 25 $ une fois pour Google Play. Les proxies et partenariats sont le seul poste qui peut monter (0 à 60 €/mois). |
| Combien coûte un abonné Pro ? | **≈ 0,50 à 2,50 €/mois** (IA + quote-part Firestore/backend/proxy) pour un usage normal. Marge brute **≈ 85 à 92 %**. |
| Point mort ? | **≈ 3 abonnés Pro** couvrent 30 €/mois de frais fixes. ~230 à 340 abonnés Pro permettent de se verser 3 000 €/mois. |
| Prix actuellement « mis » dans les docs ? | Placeholder : **19,99 €/mois ou 199 €/an**, Business 49,99 €/mois (non codé dans l'app). |
| Prix recommandé ? | **Lancement : 14,99 €/mois ou 119 €/an.** Cible : **19,99 €/mois ou 149 €/an** (2 mois offerts). **Business : 49,99 €/mois** (3 sièges). Vendre 199 €/an est trop haut pour un particulier/flipper belge. |
| Crédits IA ? | Packs pour comptes Gratuit : **20 analyses = 2,99 €**, **60 = 6,99 €** ; pour Pro au-delà du plafond raisonnable : **100 analyses = 4,99 €**. Marge > 95 % mais nécessite un décompte serveur (non implémenté). |
| Combien vendre l'app ? | **Aujourd'hui, sans revenus récurrents : 8 à 20 k€** (actif logiciel). **À 100 abonnés Pro (~18-20 k€ d'ARR) : 35 à 70 k€.** **À 300 abonnés (~55 k€ d'ARR) : 110 à 230 k€.** Recommandation : ne pas vendre avant 6 à 12 mois de revenus récurrents. |

---

## 2. Ce que tu as déjà « mis » dans le produit

Extrait de `MONETIZATION.md` / `PlanCatalog` :

| Offre | Prix affiché dans les docs | Limites codées |
|---|---|---|
| Gratuit | 0 € | 5 analyses IA/jour (soit 150/mois max), 3 recherches sauvegardées, pas d'alertes serveur, socle local complet |
| Pro | 19,99 €/mois ou 199 €/an (indicatif) | Analyses IA « illimitées » (aucun plafond anti-abus codé), alertes serveur FCM, recherches illimitées |
| Business | 49,99 €/mois (indicatif) | Tout Pro + multi-comptes (déclaré, non implémenté) |
| Essai | — | `trialEndsAt` : Pro actif jusqu'à la date |
| Crédits IA | non définis | non implémentés |
| Paiement | — | bouton désactivé, aucun encaissement |

**Faille économique du « illimité » :** les appels IA partent de l'app vers Firebase AI et sont facturés à **ton** projet Firebase. Un compte Pro à 3 000 analyses/mois coûterait 6 à 22 €/mois de tokens (voir §3) et effacerait la marge. Il faut un plafond raisonnable (ex. 100 analyses/jour) ou des crédits au-delà.

---

## 3. Coûts variables (par utilisateur actif)

### 3.1 IA (poste principal)

Prix publics Gemini (payant, USD / million de tokens) : Gemini 3.5 Flash-Lite **0,30 $ entrée / 2,50 $ sortie** ; Gemini 3.1 Flash-Lite **0,25 $ / 1,50 $** ; Gemini 3.6/3.8 Flash **0,75 $ / 3,75 $** jusqu'au 31/12/2026, puis **1,50 $ / 7,50 $** à partir du 01/01/2027.

Hypothèse **[H]** : 1 analyse d'annonce = 2 000 tokens d'entrée (annonce + prompt) et 600 tokens de sortie ; 1 message de négociation ≈ même ordre de grandeur.

| Modèle | Coût par analyse | 150 analyses (Gratuit max/mois) | 150 analyses (Pro moyen/mois) | 3 000 analyses (Pro « illimité » abusif) |
|---|---|---|---|---|
| 3.1 Flash-Lite (0,25/1,50 $) | ≈ 0,13 €cent | ≈ 0,20 € | ≈ 0,20 € | ≈ 3,9 € |
| 3.5 Flash-Lite (0,30/2,50 $) | ≈ 0,19 €cent | ≈ 0,29 € | ≈ 0,29 € | ≈ 5,8 € |
| 3.8 Flash (1,50/7,50 $, 2027) | ≈ 0,69 €cent | ≈ 1,04 € | ≈ 1,04 € | ≈ 20,7 € |

Taux utilisé **[H]** : 1 $ = 0,92 €. Le coût réel dépend du modèle configuré dans l'app et de la longueur des annonces.

### 3.2 Firestore, FCM, Auth

Quotas gratuits (Spark et Blaze) : **50 000 lectures/jour, 20 000 écritures/jour, 20 000 suppressions/jour, 1 Gio stocké, 10 Gio de sortie/mois**. Au-delà : 0,03 $/100 000 lectures, 0,09 $/100 000 écritures, 0,01 $/100 000 suppressions, ≈ 0,15 $/Gio-mois (us-central1). **FCM et Firebase Auth sont gratuits** (Auth jusqu'à 50 000 MAU).

- **[H]** 1 utilisateur = 50 lectures/jour + 2 écritures/jour (plan, usage, alertes).
- **[H]** miroir des annonces : 6 sources × 30 annonces × 2 pages × 48 cycles/jour ≈ 17 000 écritures/jour → dans le quota gratuit ; si tu montes à 3 pages ou plus de sources, dépassement de quelques centaines de milliers d'écritures/mois → **0 à 3 $/mois**.
- À 1 000 utilisateurs actifs : lectures ≈ 1,5 M/mois (quota gratuit 1,5 M) → **≈ 0 à 2 $/mois**.
- À 10 000 utilisateurs actifs : lectures ≈ 15 M/mois → ≈ 13 M au-delà du quota ≈ **4 $** ; écritures et stockage ≈ **2 à 5 $** → **≈ 10 $/mois**.

### 3.3 Le reste

- **Backend** : VPS 5 à 15 €/mois (Hetzner, OVH) ou Render/Railway 5 à 25 $/mois avec disque persistant ; PostgreSQL managé 0 à 15 $/mois (offres gratuites possibles) ; domaine 10 à 15 €/an.
- **Proxies** : 0 € aujourd'hui (aucun proxy requis pour les 6 sources actives) ; 10 à 60 €/mois si tu ajoutes un proxy conforme ou des accès partenaires.
- **Google Play Console** : 25 $ une fois (compte développeur).
- **RevenueCat** (facultatif) : gratuit jusqu'à 2 500 $ de revenus suivis/mois, puis 1 % de tout le revenu suivi.
- **Commission Google Play** : abonnements auto-renouvelés = **15 %** (10 % de service + 5 % de facturation dans la zone US/UK/EEE, 15 % ailleurs). Google collecte la TVA UE à ta place.
- **TVA [H]** : prix TTC, TVA Belgique 21 %. Net développeur ≈ 85 % du prix HT.

Net par offre (après TVA et commission Play 15 %, avant impôt) :

| Offre | Prix TTC | HT (TVA 21 %) | Net développeur | Net/mois |
|---|---|---|---|---|
| Pro mensuel placeholder | 19,99 €/mois | 16,52 € | 14,04 € | 14,04 € |
| Pro mensuel recommandé | 14,99 €/mois | 12,39 € | 10,53 € | 10,53 € |
| Pro annuel placeholder | 199 €/an | 164,46 € | 139,79 € | 11,65 € |
| Pro annuel recommandé | 149 €/an | 123,14 € | 104,67 € | 8,72 € |
| Pro annuel lancement | 119 €/an | 98,35 € | 83,60 € | 6,97 € |
| Business mensuel | 49,99 €/mois | 41,31 € | 35,11 € | 35,11 € |
| Pack saison 3 mois (idée) | 39,99 € | 33,05 € | 28,09 € | 9,36 € |

---

## 4. Marge par abonné (hypothèse d'usage normal)

| | Gratuit | Pro | Business |
|---|---|---|---|
| IA / mois **[H]** | 20 analyses (0,04 à 0,14 €) ; max 150 (0,29 à 1,04 €) | 150 analyses (0,29 à 1,04 €) | 450 analyses (0,87 à 3,10 €) |
| Quote-part Firestore/backend/proxy **[H]** | ≈ 0,05 € | ≈ 0,60 € | ≈ 1 € |
| Coût total / mois | **0,10 à 1,10 €** | **≈ 0,90 à 1,70 €** | **≈ 2 à 4 €** |
| Net encaissé / mois | 0 € | 10,53 à 14,04 € (mensuel) ; 8,72 € (annuel 149 €) | 35,11 € |
| **Marge brute / mois** | négative (coût d'acquisition) | **≈ 9,50 à 13 €** (**≈ 85 à 92 %**) | **≈ 31 à 33 €** (**≈ 90 %**) |

Le Gratuit coûte peu tant que les utilisateurs ne saturent pas les 5 analyses/jour. Si le coût IA du Gratuit dépasse ~0,50 €/utilisateur actif, baisse la limite à 3/jour ou bascule le modèle par défaut sur Flash-Lite.

---

## 5. Point mort et scénarios

Hypothèses **[H]** : frais fixes 30 €/mois (backend 15 €, proxies 10 €, divers 5 €) ; mix 50 % mensuel / 50 % annuel ; prix cible 19,99 €/mois et 149 €/an → net moyen ≈ 11,4 €/mois/abonné. Coût variable ≈ 1,30 € → **marge ≈ 10 €/mois/abonné Pro**.

| Abonnés Pro | Revenu net mensuel | Marge après coûts variables | Marge après 30 € de frais fixes |
|---|---|---|---|
| 3 | ≈ 34 € | ≈ 30 € | ≈ 0 € (point mort) |
| 10 | ≈ 114 € | ≈ 100 € | ≈ 70 € |
| 30 | ≈ 342 € | ≈ 300 € | ≈ 270 € |
| 100 | ≈ 1 140 € | ≈ 1 000 € | ≈ 970 € |
| 300 | ≈ 3 420 € | ≈ 3 000 € | ≈ 2 970 € |

- **Se verser 3 000 €/mois** : ~300 à 340 abonnés Pro (ou ~90 clients Business, ou un mix).
- **Funnel réaliste [H]** : 1 000 installations → 3 à 5 % de conversion Pro → 30 à 50 abonnés → **≈ 340 à 570 €/mois nets**. Le vrai levier n'est donc pas le prix (+1 €/mois = +8 % de marge seulement) mais **l'acquisition et la rétention**.
- **Trésorerie** : l'annuel encaissé d'avance finance l'infrastructure ; pousser l'annuel (149 €) avec 2 mois offerts plutôt qu'une réduction mensuelle.

---

## 6. Prix recommandés

Ancrage valeur : un flipper qui gagne 500 à 1 500 € de marge sur une voiture n'a aucun mal à payer 15 à 20 €/mois si l'outil lui fait gagner ne serait-ce qu'une heure de veille par semaine ; un particulier hésite au-delà de 10 €/mois. Le produit est aujourd'hui plus utile à un **semi-pro** qu'à un particulier.

1. **Gratuit** : garder 5 analyses/jour et 3 recherches sauvegardées. Pas d'alertes serveur (coût récurrent + argument de conversion).
2. **Pro** : **19,99 €/mois, 149 €/an** (soit 12,42 €/mois, 2 mois offerts). Alternative de lancement pour les 100 premiers : **14,99 €/mois ou 119 €/an** en « prix fondateur » (à vie pour les premiers abonnés : bon levier d'acquisition et de témoignages).
3. **Business** : **49,99 €/mois ou 499 €/an**, 3 sièges inclus, +12 €/siège/mois. Ne le vendre que quand le multi-comptes existe réellement.
4. **Essai** : 7 jours, une seule fois par compte (à tracer côté serveur, sinon l'essai est infini en réinstallant).
5. **Ne pas brader** : éviter les promotions mensuelles permanentes ; préférer un mois offert sur l'annuel.
6. **Comparer avant publication** : vérifier les prix des outils de veille/analyse d'annonces existants sur le marché belge/français et te positionner au-dessus d'un simple scraper, en dessous d'un logiciel de concession.

---

## 7. Crédits IA, packs et règles de gestion

Principe : **1 crédit = 1 analyse d'annonce OU 1 brouillon de négociation** (coût IA identique ≈ 0,2 à 0,7 €cent). Les crédits **ne donnent jamais droit aux alertes serveur** (coût récurrent → Pro uniquement).

| Pack | Prix TTC | Prix/analyse | Coût IA réel/analyse | Marge |
|---|---|---|---|---|
| Découverte | 20 crédits — 2,99 € | 0,15 € | 0,002 à 0,007 € | > 95 % |
| Standard | 60 crédits — 6,99 € | 0,12 € | idem | > 95 % |
| Recharge Pro (au-delà du plafond) | 100 crédits — 4,99 € | 0,05 € | idem | > 95 % |

Règles proposées :

- **Ordre de consommation** : quota quotidien Gratuit d'abord, puis crédits. Les crédits achetés **n'expirent pas** (ou 12 mois : plus simple pour la compta, mais moins vendeur).
- **Gratuit** : peut acheter des packs sans passer Pro. **Pro** : « illimité raisonnable » plafonné à **100 analyses/jour** ; au-delà, crédits ou Business.
- **Achat** : Google Play Billing pour les packs (consommables) ; le backend (webhook Play/RevenueCat) crédite le solde dans `users/{uid}/credits/current` (lecture seule côté client, comme `entitlements/current`).
- **Sécurité** : sans décompte serveur au moment de l'appel IA, des crédits stockés côté client seraient perdus à la réinstallation et falsifiables. Deux options : (a) comptage optimiste côté client + réconciliation serveur (simple, suffisant pour de petits volumes), (b) proxy IA par le backend qui décrémente le crédit puis appelle Gemini (robuste, mais coût serveur et latence). **Tant que les crédits ne sont pas codés, ne les mets pas en vente.**
- **Remboursements / litiges** : Google Play gère les remboursements dans les 48 h ; prévoir un webhook de rétractation qui retire le crédit ou le plan.
- **Downgrade** : déjà géré pour les alertes (règles distantes supprimées par `ServerAlertSync`, contrôle serveur à l'envoi). Les crédits restants restent acquis.
- **Multi-appareils** : le solde de crédits et le plan doivent vivre côté serveur (Firestore), le cache local (7 jours pour le plan aujourd'hui) ne doit servir qu'au hors-ligne.

---

## 8. Valeur de revente de l'application

Trois méthodes, à croiser :

1. **Coût de reconstruction (plancher)** : application Android Compose + backend FastAPI + règles Firestore + tests + docs ≈ 8 à 12 semaines de développement à 500-700 €/jour **[H]** → **20 à 40 k€** de valeur de remplacement. Ce n'est pas un prix de marché, juste un plancher de négociation.
2. **Actif sans revenus** : sur les places de marché (Acquire, Flippa), une app mobile sans revenus récurrents ni audience se vend souvent **5 à 20 k€**, surtout pour le code et la marque. Un acheteur stratégique (groupe de concessions, média auto, éditeur d'outils flippers) peut monter à **15 à 35 k€** s'il veut la brique technique et le marché BE/NL.
3. **Multiple d'ARR** : petits SaaS/apps B2C avec rétention correcte ≈ **2 à 4 × ARR** ; jusqu'à 5 × si croissance forte et faible dépendance à un canal.

| Scénario | Abonnés Pro (mix 50/50) | ARR brut (TTC) | Valorisation indicative |
|---|---|---|---|
| Aujourd'hui | 0 | 0 € | **8 à 20 k€** (code + marque) |
| Traction amorcée | 50 | ≈ 9 000 € | **20 à 40 k€** |
| Rentable | 100 | ≈ 18 000 € | **35 à 70 k€** |
| Croissance | 300 | ≈ 54 000 € | **110 à 230 k€** |
| Cible Business | 100 Pro + 30 Business | ≈ 40 000 € | **80 à 180 k€** |

**Recommandation founder** : ne pas vendre maintenant. L'actif vaut 2 à 4 fois plus avec 6 à 12 mois de revenus récurrents et un taux de rétention prouvé. Si tu veux vendre vite, vise d'abord 50 abonnés payants et des captures de rétention (churn mensuel < 8 %). Points à sécuriser avant toute vente : titularité du code et des sources, CGU/RGPD, absence de dépendance à un scraping non autorisé (AutoScout24/Mobile.de), comptes Play/Firebase au nom de la société.

---

## 9. Risques et leviers

**Risques**
- **Sources** : AutoScout24 et Mobile.de sont bloqués par `robots.txt` ; les 6 sources actives peuvent casser ou bloquer → concentration du risque produit. Un partenariat/API est un coût à prévoir.
- **Coût IA** : « illimité » sans plafond + modèle Flash haut de gamme = marge négative sur les gros consommateurs.
- **Contournement** : quota IA contrôlé côté client aujourd'hui ; un utilisateur qui réinstalle peut dépasser 5 analyses/jour. Le quota serveur ou les crédits règlent le problème mais ajoutent un backend.
- **Dépendance plateforme** : 15 % Play, règles de facturation, TVA gérée par Google ; pas de web tant que Stripe/Play Billing ne sont pas branchés.
- **Saisonnalité** : marché auto plus calme en hiver ; privilégier l'annuel.

**Leviers**
- **Alertes serveur** = meilleure rétention et justification du passage payant (déjà codées, contrôle du plan côté serveur en place).
- **Annuel prépayé** = trésorerie immédiate.
- **Offre fondateur** 100 premiers abonnés à vie : acquisition + preuve sociale sans casser le prix public.
- **Partenariats** garages/marchands (Business multi-sièges) et affiliation assurance/financement à terme (prudence réglementaire).

---

## 10. Sources (consultées le 20/12/2026)

- Tarifs Gemini API (payant, par million de tokens) : [Gemini API pricing — Bearly](https://bearly.ai/guides/gemini-api-pricing), [apicostcheck — Gemini 3.5 Flash-Lite](https://apicostcheck.com/models/gemini-3.5-flash-lite/), [contextwaise — Gemini API pricing](https://contextwaise.com/gemini-api-pricing) ; page officielle : `https://ai.google.dev/gemini-api/docs/pricing`.
- Firebase / Firestore : [Firebase pricing](https://firebase.google.com/pricing), [Cloud Firestore pricing](https://cloud.google.com/firestore/pricing), [Firebase pricing plans](https://firebase.google.com/docs/projects/billing/firebase-pricing-plans?hl=en).
- Google Play (15 % sur les abonnements auto-renouvelés : 10 % de service + 5 % de facturation) : [RevenueCat — App Store & Google Play Fee Calculator](https://www.revenuecat.com/app-store-fee-calculator), [Google Play service fees](https://support.google.com/googleplay/android-developer/answer/112622).
- RevenueCat (gratuit jusqu'à 2 500 $ MTR/mois, puis 1 %) : [RevenueCat pricing](https://www.revenuecat.com/pricing).
