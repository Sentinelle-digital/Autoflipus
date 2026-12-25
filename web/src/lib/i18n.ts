import { NL } from './nl';

export type Lang = 'fr' | 'nl';
const KEY = 'flipus.lang';

function initialLang(): Lang {
  try {
    const saved = localStorage.getItem(KEY);
    if (saved === 'fr' || saved === 'nl') return saved;
  } catch {
    // Storage can be closed (private window): follow the browser.
  }
  return typeof navigator !== 'undefined' && navigator.language?.toLowerCase().startsWith('nl') ? 'nl' : 'fr';
}

export const LANG: Lang = initialLang();

/** Texts are written in French; `nl.ts` holds the Dutch ones. `{name}` marks a value to fill in. */
export function translate(lang: Lang, text: string, values: Record<string, string | number> = {}): string {
  const found = lang === 'nl' ? (NL[text] ?? text) : text;
  return found.replace(/\{(\w+)\}/g, (all, name: string) => (name in values ? String(values[name]) : all));
}

export const t = (text: string, values?: Record<string, string | number>) => translate(LANG, text, values);

export function setLang(lang: Lang) {
  try {
    localStorage.setItem(KEY, lang);
  } catch {
    return;
  }
  location.reload();
}
