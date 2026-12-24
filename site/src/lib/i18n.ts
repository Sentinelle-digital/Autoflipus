import { NL } from './nl';

export type Lang = 'fr' | 'nl';

/** La langue vient de l’adresse : /nl/… en néerlandais, le reste en français. */
export const LANG: Lang = /^\/nl(\/|$)/.test(window.location.pathname) ? 'nl' : 'fr';

export const LOCALE = LANG === 'nl' ? 'nl-BE' : 'fr-BE';

/**
 * Le texte français sert de clé. Tout nouveau texte a besoin de sa ligne dans
 * nl.ts, sinon il reste en français sur les pages néerlandaises.
 */
export function t(french: string): string {
  if (LANG === 'fr') return french;
  const key = french.trim();
  const dutch = NL[key];
  return dutch === undefined ? french : french.replace(key, () => dutch);
}

/** Retire le préfixe de langue : /nl/tarifs devient /tarifs. */
export function stripLang(pathname: string): string {
  const path = pathname.replace(/^\/nl(?=\/|$)/, '').replace(/\/+$/, '');
  return path || '/';
}

/** Adresse d’une page dans une langue, celle en cours par défaut. */
export function localPath(route: string, lang: Lang = LANG): string {
  return lang === 'nl' ? `/nl${route}` : route;
}
