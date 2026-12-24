# Sécurité de Flipus

Audit complet de décembre 2026 (app Android, backend FastAPI, règles Firestore, CI GitHub).

## Corrigé

**App Android**
- Lecteur web (groupes Facebook / Telegram) : seuls facebook.com, fb.me, fb.watch, messenger.com,
  telegram.org et t.me s'ouvrent dans l'app. Le contrôle se fait sur l'hôte réel (plus de faux
  positif `evil.tld/#facebook.com`). Tout autre site part dans le navigateur, et le pont JavaScript
  `FlipusReader` ignore les pages hors liste. Accès fichiers du WebView coupé.
- Liens d'annonces : seuls les liens http(s) sont ouverts (`SafeLinks`), jamais `intent:`, `file:`, `content:`.
- Stock local chiffré en AES-256-GCM avec une clé non exportable du Keystore Android (`LocalCrypto`),
  migration automatique de l'ancien fichier en clair.
- Déconnexion : recherches sauvegardées, posts de groupes, cache de résultats, historique, veille et
  jeton d'alertes sont effacés (`UserDataWiper`) ; le compte suivant ne voit rien.
- Aucune sauvegarde Android ni transfert d'appareil à appareil des données locales.
- HTTPS obligatoire (`network_security_config`), autorités système uniquement en release.
- Texte partagé depuis une autre app limité à 20 000 caractères.
- OkHttp 4.12.0 (okio corrigé), intercepteur de logs inutilisé retiré.

**Backend**
- Les routes d'alertes exigent un jeton Firebase par défaut (`AUTOFLIP_PLAN_ENFORCEMENT_ENABLED=true`).
- `POST /v1/scrape` exige `X-Admin-Token` (`AUTOFLIP_ADMIN_TOKEN`, jamais dans l'APK) : la clé API
  de l'APK ne permet plus de vider le budget Apify.
- Webhooks d'alerte : https uniquement, adresses internes refusées à l'enregistrement et à l'envoi
  (résolution DNS), redirections désactivées (anti-SSRF).
- Limite de 120 appels/minute par client (`AUTOFLIP_API_RATE_LIMIT_PER_MINUTE`).
- `/docs` et `/openapi.json` masqués en production ; CORS fermé par défaut ; en-têtes de sécurité.
- Base Firestore configurable (`AUTOFLIP_FIRESTORE_DATABASE_ID`) : le miroir écrit enfin dans la même
  base que l'app.
- FastAPI 0.121.3 / Starlette 0.50.0 (CVE-2025-54121, CVE-2025-62727).

**CI**
- `build-apk.yml` : droits en lecture seule, écriture réservée au job qui publie la release.
- `facebook-sync.yml` : les secrets ne sont donnés qu'aux étapes qui en ont besoin (jamais à `pip install`).

## Reste à faire (demande une décision ou un service payant)
- **Quotas côté serveur** : les appels Gemini partent de l'app et les compteurs Firestore sont écrits
  par le client. Un APK modifié peut contourner les limites Gratuit. Solution : passer l'IA et les
  compteurs par le backend ou une Cloud Function (plan Blaze) avec App Check.
- **Flux d'annonces** : `autoflip_listings` est lisible par tout compte connecté, et `/v1/listings` avec la clé API.
- **Clé de signature** : la CI signe un build release avec la clé privée dès que les secrets GitHub
  `KEYSTORE_BASE64` et `KEYSTORE_PASSWORD` existent. Sans eux, l'APK reste un build debug signé avec la
  clé publique du dépôt. Le passage à la clé privée demande de réinstaller l'app une fois.
- **Obfuscation R8** : désactivée ; à activer avec des règles de conservation et un test du build release.
- Posts de groupes (numéros de vendeurs) encore en clair dans les préférences privées de l'app.
