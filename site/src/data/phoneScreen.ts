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
    tabLabel: 'Sourcing',
    headerTitle: 'Flipus',
    headerSubtitle: 'Sourcing européen · 6 marchés',
    vehicleName: 'Audi Q8 55 TFSI S-Line',
    vehicleMeta: 'DE · Düsseldorf · 2021 · 58 400 km',
    priceLabel: 'Prix affiché',
    priceValue: '54 900 €',
    highlightLabel: 'Marge estimée',
    highlightValue: '+5 300 €',
    riskLabel: 'Vigilance',
    riskValue: '18 / 100',
    rows: [
      { label: 'Golf R 2.0 TSI · NL', value: '28 900 €' },
      { label: 'RS6 Avant · LU', value: '92 500 €' },
      { label: 'BMW 320d Touring · BE', value: '24 800 €' },
      { label: 'Plafond Q8 conseillé', value: '56 400 €', accent: true },
    ],
    actionLabel: 'Ouvrir l’analyse complète',
  },
  rentabilite: {
    id: 'rentabilite',
    tabLabel: 'Rentabilité',
    headerTitle: 'Analyse marge',
    headerSubtitle: 'Scénario réaliste · Exemple',
    vehicleName: 'Volkswagen Golf R',
    vehicleMeta: 'NL · Eindhoven · 2020 · 64 200 km',
    priceLabel: 'Achat estimé',
    priceValue: '28 900 €',
    highlightLabel: 'Marge nette',
    highlightValue: '+3 500 €',
    riskLabel: 'Plafond achat',
    riskValue: '29 400 €',
    rows: [
      { label: 'Prix cible revente', value: '34 200 €' },
      { label: 'Transport & export NL', value: '980 €' },
      { label: 'Préparation & contrôle', value: '820 €' },
      { label: 'Scénario prudent', value: '+2 130 €', accent: true },
    ],
    actionLabel: 'Générer offre FR / NL',
  },
  import: {
    id: 'import',
    tabLabel: 'Import-Export',
    headerTitle: 'Dossier import',
    headerSubtitle: 'Corridor DE → BE · Checklist',
    vehicleName: 'Couloir Allemagne → Belgique',
    vehicleMeta: 'Teil I/II · COC · Vignette E705',
    priceLabel: 'Frais indicatifs',
    priceValue: '1 150 – 1 850 €',
    highlightLabel: 'Délai moyen',
    highlightValue: '6 à 12 j',
    riskLabel: 'Régime TVA',
    riskValue: 'À confirmer',
    rows: [
      { label: 'Teil I & Teil II originaux', value: 'Requis', accent: true },
      { label: 'Certificat de conformité COC', value: 'Requis' },
      { label: 'Plaques transit / transport', value: '180 – 650 €' },
      { label: 'Contrôle technique & E705', value: 'À valider' },
    ],
    actionLabel: 'Exporter checklist PDF/CSV',
  },
};
