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
    name: 'Belgique',
    cityHub: 'Bruxelles, Anvers',
    mapX: 356,
    mapY: 224,
    currency: 'EUR',
    summary:
      'Entre l’offre néerlandaise, l’offre allemande et les acheteurs francophones. Le Car-Pass rend le kilométrage facile à vérifier.',
    keyPoints: [
      'Annonces en français et en néerlandais',
      'Kilométrage vérifiable avec le Car-Pass',
      'Revente sur place, sans transport',
    ],
    importNote:
      'Pour une voiture venue d’ailleurs : vignette 705, certificat de conformité et preuve du kilométrage.',
    lezNote: 'Zones de basses émissions actives à Bruxelles, Anvers et Gand.',
    typicalCategories: 'Berlines, breaks, SUV familiaux, hybrides',
  },
  {
    code: 'NL',
    name: 'Pays-Bas',
    cityHub: 'Amsterdam, Utrecht',
    mapX: 374,
    mapY: 186,
    currency: 'EUR',
    summary:
      'Beaucoup de voitures de société bien suivies, et un grand choix d’hybrides et d’électriques.',
    keyPoints: [
      'Vos messages rédigés en néerlandais',
      'Prix export souvent plus bas, hors taxe BPM',
      'Kilométrage vérifiable au registre NAP',
    ],
    importNote:
      'Demandez par écrit si le prix affiché est le prix export, sans la taxe BPM.',
    lezNote: 'Zones environnementales dans plusieurs villes, avec des règles par commune.',
    typicalCategories: 'Électriques, hybrides rechargeables, leasing',
  },
  {
    code: 'LU',
    name: 'Luxembourg',
    cityHub: 'Luxembourg-Ville',
    mapX: 382,
    mapY: 254,
    currency: 'EUR',
    summary:
      'Des voitures souvent récentes, bien équipées et entretenues chez le constructeur.',
    keyPoints: [
      'Voitures de direction, première main',
      'Radiation et plaques de transit à prévoir',
      'À côté de la Belgique, de la France et de l’Allemagne',
    ],
    importNote:
      'Vérifiez la TVA si la voiture a moins de 6 mois ou moins de 6 000 km.',
    lezNote: 'Vérifiez surtout les règles de la ville où vous revendez.',
    typicalCategories: 'Premium récents, coupés, SUV haut de gamme',
  },
  {
    code: 'FR',
    name: 'France',
    cityHub: 'Paris, Lyon, Lille',
    mapX: 312,
    mapY: 310,
    currency: 'EUR',
    summary:
      'Un très grand choix de voitures et d’utilitaires, pour acheter comme pour revendre.',
    keyPoints: [
      'Des écarts de prix entre les régions',
      'Historique gratuit avec HistoVec',
      'Malus écologique à prévoir à l’import',
    ],
    importNote:
      'Prévoyez le quitus fiscal, le contrôle technique et le certificat de conformité.',
    lezNote: 'Certaines grandes villes limitent la circulation selon la vignette Crit’Air.',
    typicalCategories: 'Citadines, compactes sportives, utilitaires',
  },
  {
    code: 'DE',
    name: 'Allemagne',
    cityHub: 'Munich, Stuttgart, Cologne',
    mapX: 462,
    mapY: 222,
    currency: 'EUR',
    summary:
      'Un choix immense de modèles allemands et d’options rares. Comptez bien le transport.',
    keyPoints: [
      'Plaques de transit ou camion à prévoir',
      'Carnet d’entretien et accidents à vérifier',
      'Marge calculée import compris',
    ],
    importNote:
      'Exigez les papiers Teil I et Teil II, et le rapport de contrôle TÜV.',
    lezNote: 'Vignette environnementale Umweltplakette exigée dans la majorité des villes.',
    typicalCategories: 'Berlines premium, breaks sportifs, GT, SUV',
  },
  {
    code: 'ES',
    name: 'Espagne',
    cityHub: 'Madrid, Barcelone',
    mapX: 228,
    mapY: 438,
    currency: 'EUR',
    summary:
      'Des voitures peu exposées au sel de l’hiver. Le transport pèse plus lourd dans le calcul.',
    keyPoints: [
      'Transport longue distance dans la marge',
      'Rapport officiel de la DGT à demander',
      'Délais plus longs à prévoir',
    ],
    importNote:
      'Vérifiez qu’aucun crédit ne court sur la voiture avant de payer.',
    lezNote: 'Zones de bajas emisiones (ZBE) dans les grandes agglomérations espagnoles.',
    typicalCategories: 'Coupés, cabriolets, modèles essence',
  },
];
