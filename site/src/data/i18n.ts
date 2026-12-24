/**
 * Architecture prête pour une internationalisation ultérieure (FR actif, NL / DE / EN prévus).
 * Aucune traduction approximative automatique n'est embarquée à ce stade.
 */
export type SupportedLocale = 'fr' | 'nl' | 'de' | 'en';

export const ACTIVE_LOCALE: SupportedLocale = 'fr';

export const LOCALE_REGISTRY: Record<
  SupportedLocale,
  { label: string; enabled: boolean; htmlLang: string }
> = {
  fr: { label: 'Français', enabled: true, htmlLang: 'fr' },
  nl: { label: 'Nederlands', enabled: false, htmlLang: 'nl' },
  de: { label: 'Deutsch', enabled: false, htmlLang: 'de' },
  en: { label: 'English', enabled: false, htmlLang: 'en' },
};
