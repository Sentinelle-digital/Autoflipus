export type MarketCode = 'BE' | 'NL' | 'LU' | 'FR' | 'DE' | 'ES';

export interface EuropeanMarket {
  code: MarketCode;
  name: string;
  cityHub: string;
  mapX: number; // Position dans le repère SVG 0..760
  mapY: number; // Position dans le repère SVG 0..560
  currency: string;
  role: string;
  summary: string;
  keyPoints: string[];
  importNote: string;
  lezNote: string;
  portalCaveat: string;
  typicalCategories: string;
}

export const EUROPEAN_MARKETS: EuropeanMarket[] = [
  {
    code: 'BE',
    name: 'Belgique',
    cityHub: 'Bruxelles · Anvers',
    mapX: 356,
    mapY: 224,
    currency: 'EUR',
    role: 'Marché pivot & revente',
    summary:
      'Point d’ancrage central entre l’offre néerlandaise, allemande et la demande francophone. Fort intérêt pour la transparence Car-Pass et les historiques documentés.',
    keyPoints: [
      'Lecture bilingue FR / NL des annonces',
      'Repères de contrôle Car-Pass & demande d’immatriculation',
      'Comparaison directe avec le prix de revente local',
    ],
    importNote:
      'Vérifier la vignette E705, le certificat de conformité (COC) et l’attestation kilométrique lors d’une entrée depuis un autre État membre.',
    lezNote: 'Zones de basses émissions actives à Bruxelles, Anvers et Gand.',
    portalCaveat:
      'La disponibilité des annonces dépend des sources accessibles au moment de la recherche.',
    typicalCategories: 'Berlines, breaks, SUV familiaux, hybrides',
  },
  {
    code: 'NL',
    name: 'Pays-Bas',
    cityHub: 'Amsterdam · Utrecht',
    mapX: 374,
    mapY: 186,
    currency: 'EUR',
    role: 'Flottes & hybrides',
    summary:
      'Marché reconnu pour le renouvellement rapide des flottes d’entreprise, le suivi d’entretien digital et une forte proportion de modèles électrifiés.',
    keyPoints: [
      'Assistance de négociation en néerlandais',
      'Prise en compte du régime BPM à l’exportation',
      'Vigilance sur la cohérence NAP / kilométrage',
    ],
    importNote:
      'Pour les véhicules récents, contrôler la distinction entre prix export hors BPM et prix marché intérieur TTC.',
    lezNote: 'Zones milieuzone et zones zéro émission en expansion selon les communes.',
    portalCaveat:
      'L’accès aux portails externes varie selon leurs conditions techniques et disponibilité.',
    typicalCategories: 'Électriques, hybrides rechargeables, leasing',
  },
  {
    code: 'LU',
    name: 'Luxembourg',
    cityHub: 'Luxembourg-Ville',
    mapX: 382,
    mapY: 254,
    currency: 'EUR',
    role: 'Finitions hautes & faibles kilométrages',
    summary:
      'Un parc proportionnellement jeune, souvent bien équipé et suivi dans le réseau constructeur, pertinent pour le sourcing qualitatif.',
    keyPoints: [
      'Repérage des véhicules première main de direction',
      'Suivi des démarches de radiation et plaques transit',
      'Proximité logistique immédiate avec BE, FR et DE',
    ],
    importNote:
      'Contrôler le statut TVA sur les véhicules de moins de 6 mois ou moins de 6 000 km avant achat intra-UE.',
    lezNote: 'Exigences de normes Euro harmonisées avec les axes frontaliers.',
    portalCaveat:
      'Volume plus restreint nécessitant une veille régulière selon les sources disponibles.',
    typicalCategories: 'Premium récents, coupés, SUV haut de gamme',
  },
  {
    code: 'FR',
    name: 'France',
    cityHub: 'Paris · Lyon · Lille',
    mapX: 312,
    mapY: 310,
    currency: 'EUR',
    role: 'Profondeur de marché',
    summary:
      'Volume important de véhicules particuliers et utilitaires permettant à la fois le sourcing ciblé et la comparaison de prix de revente.',
    keyPoints: [
      'Analyse des écarts de cote entre régions',
      'Repères HistoVec et contrôle technique',
      'Anticipation du malus écologique selon le profil importé',
    ],
    importNote:
      'Prévoir le quitus fiscal, le contrôle technique conforme et la vérification du COC avant immatriculation.',
    lezNote: 'Crit’Air requis dans de nombreuses métropoles (ZFE-m).',
    portalCaveat:
      'Certains portails appliquent des restrictions ; l’import par partage ou collage reste toujours possible.',
    typicalCategories: 'Citadines, compactes sportives, utilitaires',
  },
  {
    code: 'DE',
    name: 'Allemagne',
    cityHub: 'Munich · Stuttgart · Cologne',
    mapX: 462,
    mapY: 222,
    currency: 'EUR',
    role: 'Référence premium & choix large',
    summary:
      'Plus vaste réservoir européen de modèles allemands et de configurations spécifiques, demandant une rigueur accrue sur les frais de rapatriement et l’historique.',
    keyPoints: [
      'Prise en compte des plaques transit et transport',
      'Contrôle strict des carnets numériques et accrochages',
      'Comparaison directe de la marge nette une fois importé',
    ],
    importNote:
      'Vérifier les papiers Teil I et Teil II, le rapport HU/TÜV ainsi que le statut TVA (MwSt. ausweisbar) pour les pros.',
    lezNote: 'Vignette environnementale Umweltplakette exigée dans la majorité des villes.',
    portalCaveat:
      'La consultation automatisée dépend en permanence de l’accessibilité réelle des sources.',
    typicalCategories: 'Berlines premium, breaks sportifs, GT, SUV',
  },
  {
    code: 'ES',
    name: 'Espagne',
    cityHub: 'Madrid · Barcelone',
    mapX: 228,
    mapY: 438,
    currency: 'EUR',
    role: 'Sourcing complémentaire & châssis sains',
    summary:
      'Marché utile pour certains modèles spécifiques ou peu exposés au sel hivernal, avec un calcul précis des coûts logistiques longue distance.',
    keyPoints: [
      'Intégration du transport longue distance dans la marge',
      'Vérification de l’historique administratif (rapport DGT)',
      'Suivi des délais de rapatriement dans le portefeuille',
    ],
    importNote:
      'Vérifier la basse administrative d’exportation et l’absence de charges (reserva de dominio) avant paiement.',
    lezNote: 'Zones de bajas emisiones (ZBE) dans les grandes agglomérations espagnoles.',
    portalCaveat:
      'Couverture dépendante des portails accessibles et des annonces importées manuellement.',
    typicalCategories: 'Coupés, cabriolets, modèles thermiques sains',
  },
];
