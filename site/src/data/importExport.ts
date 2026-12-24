import type { MarketCode } from './markets';

export interface ImportStep {
  step: string;
  title: string;
  duration: string;
  summary: string;
  checks: string[];
}

export interface CorridorGuide {
  id: string;
  from: MarketCode;
  to: MarketCode;
  keyDocuments: string[];
  costBreakdown: { item: string; estimate: string; note: string }[];
  warning: string;
  typicalDays: string;
}

export const IMPORT_EXPORT_STEPS: ImportStep[] = [
  {
    step: '01',
    title: 'Vérifiez le vendeur',
    duration: 'Jour 0',
    summary:
      'Avant tout acompte, confirmez l’identité du vendeur et la TVA.',
    checks: [
      'Type de facture : TVA sur la marge ou prix hors taxe',
      'Numéro de TVA du professionnel vérifié sur VIES',
      'Prix export confirmé par écrit',
    ],
  },
  {
    step: '02',
    title: 'Contrôlez les papiers',
    duration: 'Jour 1–2',
    summary:
      'Un seul document manquant peut bloquer l’immatriculation pendant des semaines.',
    checks: [
      'Photo lisible du certificat d’immatriculation complet',
      'Certificat de conformité et dernier contrôle technique',
      'Kilométrage confirmé : Car-Pass, NAP, HistoVec ou DGT',
    ],
  },
  {
    step: '03',
    title: 'Payez et organisez le transport',
    duration: 'Jour 3–5',
    summary:
      'Choisissez entre le camion et les plaques de transit assurées.',
    checks: [
      'Virement bancaire, jamais d’espèces au-delà du plafond légal',
      'Plaques de transit ou transporteur assuré',
      'Photos de la voiture au chargement',
    ],
  },
  {
    step: '04',
    title: 'Mettez la voiture en règle',
    duration: 'Jour 6–10',
    summary:
      'À l’arrivée, terminez les démarches avant de mettre en vente.',
    checks: [
      'Vignette 705 en Belgique, quitus fiscal en France',
      'Hors Union européenne : douane et TVA d’importation',
      'Norme Euro et accès aux grandes villes',
    ],
  },
  {
    step: '05',
    title: 'Préparez la vente',
    duration: 'Jour 10–14',
    summary:
      'Notez chaque dépense pour connaître votre vraie marge.',
    checks: [
      'Dépenses réelles comparées au prix prévu',
      'Contrôle technique et historique prêts pour l’acheteur',
      'Factures classées pour la comptabilité',
    ],
  },
];

export const CORRIDOR_GUIDES: CorridorGuide[] = [
  {
    id: 'de-be',
    from: 'DE',
    to: 'BE',
    keyDocuments: [
      'Papiers allemands Teil I et Teil II (originaux)',
      'Certificat de conformité européen ',
      'Facture ou contrat d’achat avec mentions TVA',
      'Vignette 705, à demander à l’arrivée',
      'Contrôle technique belge avant immatriculation / revente',
    ],
    costBreakdown: [
      { item: 'Plaques transit / Zoll ou transport camion', estimate: '220 – 750 €', note: 'Selon distance et assurance' },
      { item: 'Vignette 705 et dossier', estimate: '0 – 120 €', note: 'Frais éventuels de mandataire' },
      { item: 'Contrôle technique & demande immat.', estimate: '80 – 160 €', note: 'Variable selon région' },
      { item: 'Remise en état / préparation vente', estimate: '400 – 1 200 €', note: 'À ajuster après inspection' },
    ],
    warning:
      'Demandez si la voiture a eu un accident, et vérifiez que Teil I et Teil II sont bien là.',
    typicalDays: '6 à 12 jours ouvrables',
  },
  {
    id: 'nl-fr',
    from: 'NL',
    to: 'FR',
    keyDocuments: [
      'Kentekencard + déclaration de radiation export (uitvoerverklaring)',
      'Relevé kilométrique néerlandais (NAP / RDW)',
      'Certificat de conformité ',
      'Quitus fiscal auprès du service des impôts français',
      'Contrôle technique conforme & dossier ANTS',
    ],
    costBreakdown: [
      { item: 'Plaques export NL / transport', estimate: '190 – 680 €', note: 'Selon trajet et mode d’acheminement' },
      { item: 'Plaques provisoires WW (si besoin)', estimate: '60 – 110 €', note: 'Pour circulation temporaire FR' },
      { item: 'Contrôle technique français', estimate: '75 – 110 €', note: 'Si véhicule > 4 ans' },
      { item: 'Malus écologique éventuel', estimate: 'Variable', note: 'Dépend CO₂, année et 1re immat. FR' },
    ],
    warning:
      'Le prix export, sans la taxe BPM, est différent du prix affiché aux Néerlandais. Calculez aussi le malus avant de faire une offre.',
    typicalDays: '7 à 14 jours ouvrables',
  },
  {
    id: 'lu-be',
    from: 'LU',
    to: 'BE',
    keyDocuments: [
      'Certificat d’immatriculation luxembourgeois complet (parties grise et jaune)',
      'Attestation de mise hors circulation pour l’export',
      'Certificat de conformité européen ',
      'Facture détaillant la mention TVA ou régime marge',
      'Vignette 705 et contrôle technique belge',
    ],
    costBreakdown: [
      { item: 'Transport / rapatriement court trajet', estimate: '120 – 380 €', note: 'Proximité frontalière' },
      { item: 'Papiers et vignette 705', estimate: '0 – 90 €', note: 'Rapide si dossier complet' },
      { item: 'Contrôle technique belge', estimate: '80 – 150 €', note: 'Avec demande d’immatriculation' },
      { item: 'Préparation esthétique / révision', estimate: '350 – 950 €', note: 'Selon état du véhicule' },
    ],
    warning:
      'Une voiture de moins de 6 mois ou de moins de 6 000 km est taxée comme une neuve.',
    typicalDays: '4 à 8 jours ouvrables',
  },
  {
    id: 'es-fr',
    from: 'ES',
    to: 'FR',
    keyDocuments: [
      'Permiso de circulación & Ficha técnica (ITV)',
      'Rapport DGT confirmant l’absence de charges ou gages',
      'Radiation exportation (baja por exportación)',
      'Certificat de conformité ',
      'Quitus fiscal français + contrôle technique',
    ],
    costBreakdown: [
      { item: 'Transport camion porte-voiture longue distance', estimate: '650 – 1 350 €', note: 'Fortement recommandé sur Es → FR' },
      { item: 'Démarches gestoría export ES', estimate: '90 – 220 €', note: 'Radiation & rapport administratif' },
      { item: 'Contrôle technique & plaques WW', estimate: '135 – 220 €', note: 'Selon type de véhicule' },
      { item: 'Malus / préparation vente', estimate: 'Variable', note: 'À simuler avant réservation' },
    ],
    warning:
      'Demandez le rapport officiel espagnol avant de payer : il montre si un crédit court encore sur la voiture.',
    typicalDays: '10 à 18 jours ouvrables',
  },
];

