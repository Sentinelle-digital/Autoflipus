# Sécurité de Flipus

Mise à jour : 25 décembre 2026. Couvre l'application Android, la version web, le serveur, les règles Firestore et GitHub Actions.

**Signaler une faille** : écris à contact@flipus.be, sans ouvrir d'issue publique.

## En place

**App Android**
- Lecteur web (groupes Facebook / Telegram) : seuls facebook.com, fb.me, fb.watch, messenger.com,
  telegram.org et t.me s'ouvrent dans l'app. Le contrôle se fait sur l'hôte réel (plus de faux
  positif `evil.tld/#facebook.com`). Tout autre site part dans le navigateur, et le pont JavaScript
  `FlipusReader` ignore les pages hors liste. Accès fichiers du WebView coupé.
- Liens d'annonces : seuls les liens http(s) sont ouverts (`SafeLinks`), jamais `intent:`, `file:`, `content:`.
- Stock local chiffré en AES-256-GCM avec une clé non exportable du Keystore Android (`LocalCrypto`),
  migration automatique de l'ancien fichier en clair.
- Posts de groupes (numéros de vendeurs) chiffrés de la même façon ; les anciens sont réécrits à la première lecture.
- Verrouillage facultatif par l'empreinte ou le code du téléphone (`AppLock`), à l'ouverture et après une minute
  d'absence. Android 13 ou plus : l'aperçu dans les applis récentes est masqué quand il est activé.
- Autorisations Android : notifications, et position approximative seulement après un appui sur « Utiliser ma
  position ». Elle est lue une fois, arrondie à environ un kilomètre et gardée sur le téléphone. Les distances sont
  calculées sur le téléphone avec une liste de villes embarquée.
- Déconnexion : ville ou position de « Près de moi », recherches sauvegardées, posts de groupes, cache de résultats, historique, veille et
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
- Limite de 120 appels/minute par client (`AUTOFLIP_API_RATE_LIMIT_PER_MINUTE`), comptée sur l'adresse donnée
  par Fly.io (`Fly-Client-IP`).
- `/docs` et `/openapi.json` masqués en production ; CORS fermé par défaut ; en-têtes de sécurité.
- Alertes : seul le propriétaire peut lire, modifier ou supprimer les siennes ; le forfait est revérifié à l'envoi.
- Paiement : signature des webhooks Stripe vérifiée, et seul le serveur écrit le forfait.
- Suppression de compte : abonnement, alertes, données et connexion effacés par le serveur.
- FastAPI 0.168.4 / Starlette 1.11.2, sans faille connue au 25 décembre 2026.

**Publication**
- La version publiée est un build release signé avec une clé privée, gardée dans les secrets GitHub.
  Sans cette clé, la publication s'arrête : une version signée avec une clé de test ne sort jamais.
- Aucune clé de signature dans le dépôt. L'ancienne clé de test Android (mot de passe public « android ») reste
  visible dans l'historique Git : elle n'a jamais signé la version publiée actuelle et ne sert plus.
- Les actions GitHub externes qui touchent au serveur ou à la publication sont figées sur une version précise.
- `build-apk.yml` : droits en lecture seule, écriture réservée au job qui publie la version.
- `facebook-sync.yml` : les secrets ne sont donnés qu'aux étapes qui en ont besoin.
- Les journaux GitHub Actions sont publics : aucun secret ni journal du serveur ne doit y être affiché.

## Risques connus, à traiter
- **Limites du forfait Gratuit** : contrôlées par l'application, sauf les alertes et les
  recherches de la version web, comptées par le serveur. Un APK modifié peut les contourner.
- **IA** : coupée. Les appels passent par le serveur avec une limite par compte ; pas encore essayé avec une vraie clé.
- **Clé API du serveur** : elle est dans l'APK, donc publique. Elle donne accès aux
  annonces publiques et à l'état des sources ; les alertes et le compte exigent en plus un jeton Firebase.
- **Annonces partagées** : `autoflip_listings` est lisible par tout compte connecté. Le miroir n'est pas activé
  sur le serveur en ligne.
- **Obfuscation R8** : désactivée ; à activer avec des règles de conservation et un test du build release.
