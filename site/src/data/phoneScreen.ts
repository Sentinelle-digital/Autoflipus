import { t } from '../lib/i18n';
/**
 * Configuration éditable de l'écran du mockup 3D Samsung S26.
 * Tu peux modifier librement les textes, chiffres, ou renseigner `screenshotUrl`
 * (ex: '/assets/mon-ecran-android.png') pour afficher ta vraie capture d'écran.
 */
export type PhoneScreenTab = 'sourcing' | 'rentabilite' | 'import';

export interface PhoneScreenPreset {
  id: PhoneScreenTab;
  tabLabel: string;
  headerTitle: string;
  headerSubtitle: string;
  /** Optionnel : remplace le rendu canvas par une vraie image/capture */
  screenshotUrl?: string;
  vehicleName: string;
  vehicleMeta: string;
  priceLabel: string;
  priceValue: string;
  highlightLabel: string;
  highlightValue: string;
  riskLabel: string;
  riskValue: string;
  rows: { label: string; value: string; accent?: boolean }[];
  actionLabel: string;
}

export const SAMSUNG_S26_SCREENS: Record<PhoneScreenTab, PhoneScreenPreset> = {
  sourcing: {
    id: 'sourcing',
    tabLabel: t('Trouver'),
    headerTitle: 'Flipus',
    headerSubtitle: t('Neuf pays en une recherche'),
    vehicleName: 'Audi Q8 55 TFSI S-Line',
    vehicleMeta: 'DE · Düsseldorf · 2021 · 58 400 km',
    priceLabel: t('Prix affiché'),
    priceValue: '54 900 €',
    highlightLabel: t('Marge estimée'),
    highlightValue: '+5 300 €',
    riskLabel: 'Vigilance',
    riskValue: '18 / 100',
    rows: [
      { label: t('Golf R 2.0 TSI · NL'), value: '28 900 €' },
      { label: 'RS6 Avant · LU', value: '92 500 €' },
      { label: 'BMW 320d Touring · BE', value: '24 800 €' },
      { label: t('Plafond Q8 conseillé'), value: '56 400 €', accent: true },
    ],
    actionLabel: t('Ouvrir la fiche complète'),
  },
  rentabilite: {
    id: 'rentabilite',
    tabLabel: t('Calculer'),
    headerTitle: t('Votre marge'),
    headerSubtitle: t('Scénario réaliste'),
    vehicleName: 'Volkswagen Golf R',
    vehicleMeta: 'NL · Eindhoven · 2020 · 64 200 km',
    priceLabel: t('Achat estimé'),
    priceValue: '28 900 €',
    highlightLabel: t('Marge nette'),
    highlightValue: '+3 500 €',
    riskLabel: 'Plafond achat',
    riskValue: '29 400 €',
    rows: [
      { label: t('Prix cible revente'), value: '34 200 €' },
      { label: t('Transport & export NL'), value: '980 €' },
      { label: t('Préparation & contrôle'), value: '820 €' },
      { label: t('Scénario prudent'), value: '+2 130 €', accent: true },
    ],
    actionLabel: t('Préparer mon offre'),
  },
  import: {
    id: 'import',
    tabLabel: t('Importer'),
    headerTitle: t('Votre import'),
    headerSubtitle: t('Allemagne vers Belgique'),
    vehicleName: t('Papiers à réunir'),
    vehicleMeta: t('Teil I/II · COC · Vignette E705'),
    priceLabel: t('Frais indicatifs'),
    priceValue: '1 150 – 1 850 €',
    highlightLabel: t('Délai moyen'),
    highlightValue: '6 à 12 j',
    riskLabel: 'Régime TVA',
    riskValue: t('À confirmer'),
    rows: [
      { label: t('Teil I & Teil II originaux'), value: t('Requis'), accent: true },
      { label: t('Certificat de conformité COC'), value: t('Requis') },
      { label: t('Plaques transit / transport'), value: '180 – 650 €' },
      { label: t('Contrôle technique & E705'), value: t('À valider') },
    ],
    actionLabel: t('Voir la liste complète'),
  },
};
