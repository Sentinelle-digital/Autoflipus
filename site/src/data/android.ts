declare const __ANDROID_OPEN__: boolean;

/** Vrai par défaut. Construire avec ANDROID_OPEN=0 referme le téléchargement. */
export const ANDROID_OPEN = __ANDROID_OPEN__;

export const ANDROID_CTA = ANDROID_OPEN ? 'Télécharger pour Android' : 'Flipus sur Android';

/** Ce lien donne toujours la dernière version publiée. */
export const APK_URL =
  'https://github.com/Sentinelle-digital/Autoflipus/releases/download/latest-apk/Flipus.apk';

export const TRIAL_FACT = '14 jours de Pro offerts à l’inscription, sans carte.';

export const APK_FACTS = 'Gratuit · 24 Mo · Android 7 ou plus récent';
