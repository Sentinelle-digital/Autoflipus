import { t } from '../lib/i18n';
export type MarketCode = 'BE' | 'NL' | 'LU' | 'FR' | 'DE' | 'ES';

export interface EuropeanMarket {
  code: MarketCode;
  name: string;
  cityHub: string;
  mapX: number; // Position dans le repère SVG 0..760
  mapY: number; // Position dans le repère SVG 0..560
  currency: string;
  summary: string;
  keyPoints: string[];
  importNote: string;
  lezNote: string;
  typicalCategories: string;
}

export const EUROPEAN_MARKETS: EuropeanMarket[] = [
  {
    code: 'BE',
    name: t('Belgique'),
    cityHub: t('Bruxelles, Anvers'),
    mapX: 356,
    mapY: 224,
    currency: 'EUR',
    summary:
      t('Entre l’offre néerlandaise, l’offre allemande et les acheteurs francophones. Le Car-Pass rend le kilométrage facile à vérifier.'),
    keyPoints: [
      t('Annonces en français et en néerlandais'),
      t('Kilométrage vérifiable avec le Car-Pass'),
      t('Revente sur place, sans transport'),
    ],
    importNote:
      t('Pour une voiture venue d’ailleurs : vignette 705, certificat de conformité et preuve du kilométrage.'),
    lezNote: t('Zones de basses émissions actives à Bruxelles, Anvers et Gand.'),
    typicalCategories: t('Berlines, breaks, SUV familiaux, hybrides'),
  },
  {
    code: 'NL',
    name: t('Pays-Bas'),
    cityHub: t('Amsterdam, Utrecht'),
    mapX: 374,
    mapY: 186,
    currency: 'EUR',
    summary:
      t('Beaucoup de voitures de société bien suivies, et un grand choix d’hybrides et d’électriques.'),
    keyPoints: [
      t('Vos messages rédigés en néerlandais'),
      t('Prix export souvent plus bas, hors taxe BPM'),
      t('Kilométrage et contrôle technique vérifiables avec la plaque'),
    ],
    importNote:
      t('Demandez par écrit si le prix affiché est le prix export, sans la taxe BPM.'),
    lezNote: t('Zones environnementales dans plusieurs villes, avec des règles par commune.'),
    typicalCategories: t('Électriques, hybrides rechargeables, leasing'),
  },
  {
    code: 'LU',
    name: t('Luxembourg'),
    cityHub: t('Luxembourg-Ville'),
    mapX: 382,
    mapY: 254,
    currency: 'EUR',
    summary:
      t('Des voitures souvent récentes, bien équipées et entretenues chez le constructeur.'),
    keyPoints: [
      t('Voitures de direction, première main'),
      t('Radiation et plaques de transit à prévoir'),
      t('À côté de la Belgique, de la France et de l’Allemagne'),
    ],
    importNote:
      t('Vérifiez la TVA si la voiture a moins de 6 mois ou moins de 6 000 km.'),
    lezNote: t('Vérifiez surtout les règles de la ville où vous revendez.'),
    typicalCategories: t('Premium récents, coupés, SUV haut de gamme'),
  },
  {
    code: 'FR',
    name: t('France'),
    cityHub: t('Paris, Lyon, Lille'),
    mapX: 312,
    mapY: 310,
    currency: 'EUR',
    summary:
      t('Un très grand choix de voitures et d’utilitaires, pour acheter comme pour revendre.'),
    keyPoints: [
      t('Des écarts de prix entre les régions'),
      t('Historique gratuit avec HistoVec'),
      t('Malus écologique à prévoir à l’import'),
    ],
    importNote:
      t('Prévoyez le quitus fiscal, le contrôle technique et le certificat de conformité.'),
    lezNote: t('Certaines grandes villes limitent la circulation selon la vignette Crit’Air.'),
    typicalCategories: t('Citadines, compactes sportives, utilitaires'),
  },
  {
    code: 'DE',
    name: t('Allemagne'),
    cityHub: t('Munich, Stuttgart, Cologne'),
    mapX: 462,
    mapY: 222,
    currency: 'EUR',
    summary:
      t('Un choix immense de modèles allemands et d’options rares. Comptez bien le transport.'),
    keyPoints: [
      t('Plaques de transit ou camion à prévoir'),
      t('Carnet d’entretien et accidents à vérifier'),
      t('Marge calculée import compris'),
    ],
    importNote:
      t('Exigez les papiers Teil I et Teil II, et le rapport de contrôle TÜV.'),
    lezNote: t('Vignette environnementale Umweltplakette exigée dans la majorité des villes.'),
    typicalCategories: t('Berlines premium, breaks sportifs, GT, SUV'),
  },
  {
    code: 'ES',
    name: t('Espagne'),
    cityHub: t('Madrid, Barcelone'),
    mapX: 228,
    mapY: 438,
    currency: 'EUR',
    summary:
      t('Des voitures peu exposées au sel de l’hiver. Le transport pèse plus lourd dans le calcul.'),
    keyPoints: [
      t('Transport longue distance dans la marge'),
      t('Rapport officiel de la DGT à demander'),
      t('Délais plus longs à prévoir'),
    ],
    importNote:
      t('Vérifiez qu’aucun crédit ne court sur la voiture avant de payer.'),
    lezNote: t('Zones de bajas emisiones (ZBE) dans les grandes agglomérations espagnoles.'),
    typicalCategories: t('Coupés, cabriolets, modèles essence'),
  },
];
