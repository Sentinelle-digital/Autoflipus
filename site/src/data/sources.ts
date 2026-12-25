import { t } from '../lib/i18n';

/** Les 23 sites lus par l'application, par pays. Même liste que le README du dépôt. */
export const SOURCES_BY_COUNTRY: { country: string; sites: string[] }[] = [
  {
    country: t('Belgique'),
    sites: ['AutoScout24', '2ememain', 'Gocar', 'BeAutos', 'Vroom', 'Dex', 'Autohero', 'Moto-occasion', 'Occasions-motos'],
  },
  { country: t('Pays-Bas'), sites: ['AutoScout24', 'Marktplaats', 'viaBOVAG', 'AutoTrack'] },
  { country: t('Luxembourg'), sites: ['AutoScout24', 'Luxauto'] },
  {
    country: t('France'),
    sites: ['AutoScout24', 'ParuVendu', 'Autosphere', 'Aramisauto', 'Annonces-Automobile', 'CapCar', 'Autohero'],
  },
  { country: t('Allemagne'), sites: ['AutoScout24', 'Kleinanzeigen', 'Autohero'] },
  { country: t('Espagne'), sites: ['AutoScout24', 'Coches.com', 'Clicars', 'Flexicar', 'OcasionPlus', 'Autohero'] },
];

export const SOURCE_COUNT = new Set(SOURCES_BY_COUNTRY.flatMap((c) => c.sites)).size;
