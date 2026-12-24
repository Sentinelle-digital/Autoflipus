declare const __ANDROID_OPEN__: boolean;

/** Vrai quand le site est construit avec ANDROID_OPEN=1 : le téléchargement devient public. */
export const ANDROID_OPEN = __ANDROID_OPEN__;

export const ANDROID_CTA = ANDROID_OPEN ? 'Télécharger pour Android' : 'Bientôt sur Android';

/** Ce lien donne toujours la dernière version publiée. */
export const APK_URL =
  'https://github.com/Sentinelle-digital/Autoflipus/releases/download/latest-apk/Flipus.apk';

export const APK_FACTS = 'Gratuit · 24 Mo · Android 7 ou plus récent';
