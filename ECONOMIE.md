# Analyse économique de Flipus

Mise à jour : 24 décembre 2026. Ce sont des **estimations**, pas des résultats : la vente n'est pas ouverte et il n'y a encore aucun revenu. Les hypothèses sont marquées **[H]**.

## 1. En bref

| Question | Réponse |
|---|---|
| Coût fixe actuel | Quelques euros par mois : serveur Fly.io, environ 2,19 $ prévus. Site sur Cloudflare Pages et Firebase dans les quotas gratuits. Noms de domaine en plus, payés à l'année |
| Prix | Pro **19,99 €/mois**. Business 49,99 €/mois, annoncé « Bientôt » |
| Reste par abonné Pro | Environ **15,97 €/mois** après TVA et frais Stripe, avant impôts et cotisations |
| Point mort | **1 abonné Pro** couvre le serveur actuel |
| Coût de l'IA | 0 € : elle est coupée |

## 2. Ce qui reste sur chaque vente

TVA belge de 21 % incluse dans le prix **[H]**. Frais Stripe : 1,5 % + 0,25 € par carte de l'Espace économique européen.

| Offre | Prix TTC | Hors TVA | Frais Stripe | Reste |
|---|---|---|---|---|
| Pro, par mois | 19,99 € | 16,52 € | 0,55 € | **15,97 €** |
| Business, par mois (pas en vente) | 49,99 € | 41,31 € | 1,00 € | **40,31 €** |
| 20 crédits IA (en pause) | 4,99 € | 4,12 € | 0,32 € | **3,80 €** |
| 60 crédits IA (en pause) | 11,99 € | 9,91 € | 0,43 € | **9,48 €** |

Vendu par Google Play avec 15 % de commission, Pro laisserait environ 14,04 €. Règles à respecter : [MONETIZATION.md](MONETIZATION.md).

## 3. Coûts variables

**Serveur.** Une petite machine suffit aujourd'hui. Elle suit les sites une fois pour tout le monde : le coût dépend surtout du nombre de marques suivies, pas du nombre d'abonnés.

**Firebase.** Quotas gratuits par jour : 50 000 lectures, 20 000 écritures et 20 000 suppressions. Les notifications sont gratuites.

**IA, si elle est rallumée.** Prix par million de tokens relevés le 24 décembre 2026 :

| Modèle utilisé par le code | Entrée | Sortie |
|---|---|---|
| `gemini-4-hydrogen` (principal) | 1,50 $ | 7,50 $ |
| `gemini-3.5-flash-lite` (secours) | 0,30 $ | 2,50 $ |

Estimation, non mesurée : 1 à 2 centimes par analyse d'annonce. À 150 analyses par mois, un abonné Pro coûterait 1,50 à 3 €. À 3 000 analyses, 30 à 60 €, donc plus que son abonnement : une limite contrôlée par le serveur est nécessaire avant de rallumer l'IA.

**Facebook par Apify, si activé.** Environ 6,20 $ pour 1 000 annonces avec l'offre gratuite. Le code s'arrête à 4 $ par mois par défaut.

## 4. Scénarios

Abonnés Pro mensuels, sans IA, avec 5 € de frais fixes **[H]**, avant impôts, cotisations et publicité.

| Abonnés Pro | Reste par mois |
|---|---|
| 1 | 11 € |
| 10 | 155 € |
| 50 | 794 € |
| 100 | 1 592 € |
| 200 | 3 189 € |

Avec 3 à 5 % d'utilisateurs payants **[H]**, 1 000 installations donneraient 30 à 50 abonnés. Le plus important est donc de trouver des utilisateurs et de les garder, pas d'augmenter le prix.

## 5. Valeur de l'application

Ordres de grandeur **[H]** : une petite application par abonnement se vend souvent 2 à 4 fois son revenu annuel. Le tableau utilise le revenu hors TVA de Pro (16,52 € par mois).

| Situation | Revenu annuel hors TVA | Valeur indicative |
|---|---|---|
| Aujourd'hui, sans revenu | 0 € | 8 000 à 20 000 € (code et marque) |
| 50 abonnés | 9 900 € | 20 000 à 40 000 € |
| 100 abonnés | 19 800 € | 40 000 à 79 000 € |
| 300 abonnés | 59 500 € | 119 000 à 238 000 € |

Une vente après 6 à 12 mois de revenus réguliers serait bien plus favorable.

## 6. Risques

- **Sites d'annonces** : ils peuvent changer leurs pages ou bloquer l'accès.
- **IA sans limite serveur** : quelques gros utilisateurs suffiraient à effacer la marge.
- **Facebook** : seule la voie payante est prévue, donc un coût par annonce.
- **Google Play** : commission et règles de paiement différentes du téléchargement direct.

## 7. Sources

- Gemini : [tarifs officiels](https://ai.google.dev/gemini-api/docs/pricing).
- Firebase : [tarifs](https://firebase.google.com/pricing).
- Google Play : [frais de service](https://support.google.com/googleplay/android-developer/answer/112622).
- Stripe : [tarifs](https://stripe.com/be/pricing).
