# Avancement de Flipus

Mise à jour : 25 décembre 2026. `[x]` fait, `[~]` partiel ou à confirmer en réel, `[ ]` à faire.

## En ligne

- [x] Application Android signée avec la clé privée, téléchargeable sur [flipus.be/telecharger](https://flipus.be/telecharger).
- [x] Site [flipus.be](https://flipus.be), avec politique de confidentialité.
- [x] Version web [app.flipus.be](https://app.flipus.be) : recherche, stock, alertes et compte.
- [x] Projet Firebase de production : connexion, Firestore, notifications.
- [x] Serveur d'alertes sur Fly.io, une machine à Francfort.
- [x] Alertes reçues sur un vrai téléphone, envoyées par le serveur.
- [x] Avis de nouvelle version dans l'application.

## Application

- [x] Recherche dans 9 pays (revente dans 6), liste « Sources actives » avec l'état de chaque site.
- [x] « M'alerter » en un geste, avec prix, année, kilométrage, carburant et boîte.
- [x] Analyse d'une annonce collée, partagée ou depuis son lien, sans IA.
- [x] Marge, prix cible, frais d'import, formalités et zones à faibles émissions.
- [x] Radar anti-arnaque et contrôle gratuit d'une plaque néerlandaise (RDW).
- [x] Stock, dépenses, registre CSV, sauvegarde et restauration JSON.
- [x] Compte e-mail ou Google, utilisation sans compte, suppression du compte.
- [~] Bouton de suppression : la route du serveur est vérifiée en réel avec un compte jetable, le bouton reste à essayer sur un téléphone.
- [x] Application en néerlandais, selon la langue du téléphone.
- [x] « Près de moi » : ville ou position approximative, distance sur les annonces, rayon de 25 à 200 km.
- [~] « Près de moi » dépend de la ville écrite dans l'annonce ; celles sans ville connue sont proposées à part.
- [x] Recherche simplifiée : une rangée de choix et un panneau « Filtres ».
- [~] Verrouillage par empreinte ou code du téléphone : à essayer sur un vrai téléphone.
- [ ] Revue visuelle complète écran par écran et tests automatisés sur appareil.
- [ ] Alléger `AutoFlipViewModel` (1 299 lignes).

## Alertes et sources

- [x] Dernières annonces de 2ememain et Marktplaats suivies en continu.
- [x] Vroom, viaBOVAG et AutoTrack relus toutes les 15 minutes.
- [x] Une seule notification par annonce et par téléphone.
- [x] Règles d'alerte gardées dans Firestore, conservées après un redéploiement.
- [~] Marktplaats demande une marque ou un modèle dans la recherche.
- [~] Baisses de prix signalées par le serveur pour les annonces suivies : prix lus justes sur 6 sites réels, première notification à confirmer sur un téléphone.
- [ ] Facebook Marketplace et groupes publics : codé avec Apify (payant), non activé.
- [ ] Mobile.de, Leboncoin et autres sites fermés : demande une API ou un accord.

## Forfaits et paiement

- [x] Gratuit, Pro et Business, limites réglées dans `PlanCatalog`.
- [x] Essai Pro de 14 jours sans carte, une fois par adresse e-mail confirmée.
- [x] « Réserver Pro » tant que la vente est fermée.
- [x] Abonnement Stripe codé, avec page de gestion, conditions de vente et rétractation.
- [~] Achat complet en mode test à confirmer.
- [ ] Ouvrir la vente : numéro d'entreprise, envoi d'e-mails et date de fin des essais (voir [backend/README.md](backend/README.md)).
- [ ] Business : plusieurs comptes et Facebook.
- [~] Google Play : fichier sans boutons d'achat, captures et fiche prêts (workflow « Play Store files »), compte développeur à créer.

## IA (coupée)

- [x] Un seul réglage de build (`FLIPUS_AI=on`) pour la rallumer.
- [ ] API Gemini payante, obligatoire pour un usage public en Europe.
- [x] Appels à Gemini par le serveur, avec une limite par compte.
- [ ] Essai réel de l'IA par le serveur, avec la clé payante, avant de la rallumer.
- [ ] Crédits IA : codés, vente en pause.

## Qualité et sécurité

- [x] 315 tests Android, 405 tests du serveur, 47 tests de la version web, 7 tests des règles Firestore, lancés par GitHub Actions.
- [x] Stock local chiffré, HTTPS obligatoire, règles Firestore par propriétaire.
- [x] Alertes réservées à leur propriétaire, forfait vérifié par le serveur.
- [x] Marge vérifiée sur les mêmes cas dans l'application et la version web.
- [ ] Points ouverts listés dans [SECURITY.md](SECURITY.md).
- [ ] Licence du dépôt à choisir.
