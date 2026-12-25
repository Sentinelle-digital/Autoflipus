import { LANG } from './i18n';

const number = new Intl.NumberFormat(LANG === 'nl' ? 'nl-BE' : 'fr-BE', { maximumFractionDigits: 0 });

export const formatNumber = (value: number) => number.format(Math.round(value));
export const euro = (value: number) => `${formatNumber(value)} €`;
export const signedEuro = (value: number) => `${value > 0 ? '+' : ''}${euro(value)}`;
export const km = (value: number) => `${formatNumber(value)} km`;

export function formatDate(value: number | string | Date): string {
  const date = new Date(value);
  return Number.isNaN(date.getTime())
    ? ''
    : date.toLocaleDateString(LANG === 'nl' ? 'nl-BE' : 'fr-BE', { day: 'numeric', month: 'long', year: 'numeric' });
}

/** "12 500", "12.500 €" → 12500; undefined when there is no number. */
export function parseAmount(raw: string): number | undefined {
  const digits = raw.replace(/[^\d]/g, '');
  return digits ? Number(digits) : undefined;
}

/** Links come from adverts: only web addresses may become a link. */
export function safeUrl(url: string | undefined): string | undefined {
  try {
    const parsed = new URL(url ?? '');
    return parsed.protocol === 'https:' || parsed.protocol === 'http:' ? parsed.href : undefined;
  } catch {
    return undefined;
  }
}
