import { t } from '../lib/i18n';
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
    title: t('Vérifiez le vendeur'),
    duration: t('Jour 0'),
    summary:
      t('Avant tout acompte, confirmez l’identité du vendeur et la TVA.'),
    checks: [
      t('Type de facture : TVA sur la marge ou prix hors taxe'),
      t('Numéro de TVA du professionnel vérifié sur VIES'),
      t('Prix export confirmé par écrit'),
    ],
  },
  {
    step: '02',
    title: t('Contrôlez les papiers'),
    duration: t('Jour 1–2'),
    summary:
      t('Un seul document manquant peut bloquer l’immatriculation pendant des semaines.'),
    checks: [
      t('Photo lisible du certificat d’immatriculation complet'),
      t('Certificat de conformité et dernier contrôle technique'),
      t('Kilométrage confirmé : Car-Pass, NAP, HistoVec ou DGT'),
    ],
  },
  {
    step: '03',
    title: t('Payez et organisez le transport'),
    duration: t('Jour 3–5'),
    summary:
      t('Choisissez entre le camion et les plaques de transit assurées.'),
    checks: [
      t('Virement bancaire, jamais d’espèces au-delà du plafond légal'),
      t('Plaques de transit ou transporteur assuré'),
      t('Photos de la voiture au chargement'),
    ],
  },
  {
    step: '04',
    title: t('Mettez la voiture en règle'),
    duration: t('Jour 6–10'),
    summary:
      t('À l’arrivée, terminez les démarches avant de mettre en vente.'),
    checks: [
      t('Vignette 705 en Belgique, quitus fiscal en France'),
      t('Hors Union européenne : douane et TVA d’importation'),
      t('Norme Euro et accès aux grandes villes'),
    ],
  },
  {
    step: '05',
    title: t('Préparez la vente'),
    duration: t('Jour 10–14'),
    summary:
      t('Notez chaque dépense pour connaître votre vraie marge.'),
    checks: [
      t('Dépenses réelles comparées au prix prévu'),
      t('Contrôle technique et historique prêts pour l’acheteur'),
      t('Factures classées pour la comptabilité'),
    ],
  },
];

export const CORRIDOR_GUIDES: CorridorGuide[] = [
  {
    id: 'de-be',
    from: 'DE',
    to: 'BE',
    keyDocuments: [
      t('Papiers allemands Teil I et Teil II (originaux)'),
      t('Certificat de conformité européen '),
      t('Facture ou contrat d’achat avec mentions TVA'),
      t('Vignette 705, à demander à l’arrivée'),
      t('Contrôle technique belge avant immatriculation / revente'),
    ],
    costBreakdown: [
      { item: t('Plaques transit / Zoll ou transport camion'), estimate: '220 – 750 €', note: t('Selon distance et assurance') },
      { item: t('Vignette 705 et dossier'), estimate: '0 – 120 €', note: t('Frais éventuels de mandataire') },
      { item: t('Contrôle technique & demande immat.'), estimate: '80 – 160 €', note: t('Variable selon région') },
      { item: t('Remise en état / préparation vente'), estimate: '400 – 1 200 €', note: t('À ajuster après inspection') },
    ],
    warning:
      t('Demandez si la voiture a eu un accident, et vérifiez que Teil I et Teil II sont bien là.'),
    typicalDays: t('6 à 12 jours ouvrables'),
  },
  {
    id: 'de-nl',
    from: 'DE',
    to: 'NL',
    keyDocuments: [
      t('Papiers allemands Teil I et Teil II (originaux)'),
      t('Facture ou contrat d’achat signé, avec le numéro de châssis'),
      t('Pièce d’identité pour le rendez-vous au RDW'),
      t('Déclaration de la taxe BPM au fisc néerlandais, après le rendez-vous'),
      t('Certificat de conformité, s’il est disponible'),
    ],
    costBreakdown: [
      { item: t('Plaques transit / Zoll ou transport camion'), estimate: '220 – 750 €', note: t('Selon distance et assurance') },
      { item: t('Contrôle d’identité et immatriculation au RDW'), estimate: t('Tarif RDW'), note: t('Voir le tarif du jour sur rdw.nl') },
      { item: t('Taxe BPM restante'), estimate: t('Variable'), note: t('Selon CO₂, âge et état de la voiture') },
      { item: t('Remise en état / préparation vente'), estimate: '400 – 1 200 €', note: t('À ajuster après inspection') },
    ],
    warning:
      t('Calculez la taxe BPM avant de faire une offre : elle peut manger toute la marge.'),
    typicalDays: t('Selon le rendez-vous au RDW'),
  },
  {
    id: 'nl-fr',
    from: 'NL',
    to: 'FR',
    keyDocuments: [
      t('Kentekencard + déclaration de radiation export (uitvoerverklaring)'),
      t('Relevé kilométrique néerlandais (NAP / RDW)'),
      t('Certificat de conformité '),
      t('Quitus fiscal auprès du service des impôts français'),
      t('Contrôle technique conforme & dossier ANTS'),
    ],
    costBreakdown: [
      { item: t('Plaques export NL / transport'), estimate: '190 – 680 €', note: t('Selon trajet et mode d’acheminement') },
      { item: t('Plaques provisoires WW (si besoin)'), estimate: '60 – 110 €', note: t('Pour circulation temporaire FR') },
      { item: t('Contrôle technique français'), estimate: '75 – 110 €', note: t('Si véhicule > 4 ans') },
      { item: t('Malus écologique éventuel'), estimate: t('Variable'), note: t('Dépend CO₂, année et 1re immat. FR') },
    ],
    warning:
      t('Le prix export, sans la taxe BPM, est différent du prix affiché aux Néerlandais. Calculez aussi le malus avant de faire une offre.'),
    typicalDays: t('7 à 14 jours ouvrables'),
  },
  {
    id: 'lu-be',
    from: 'LU',
    to: 'BE',
    keyDocuments: [
      t('Certificat d’immatriculation luxembourgeois complet (parties grise et jaune)'),
      t('Attestation de mise hors circulation pour l’export'),
      t('Certificat de conformité européen '),
      t('Facture détaillant la mention TVA ou régime marge'),
      t('Vignette 705 et contrôle technique belge'),
    ],
    costBreakdown: [
      { item: t('Transport / rapatriement court trajet'), estimate: '120 – 380 €', note: t('Proximité frontalière') },
      { item: t('Papiers et vignette 705'), estimate: '0 – 90 €', note: t('Rapide si dossier complet') },
      { item: t('Contrôle technique belge'), estimate: '80 – 150 €', note: t('Avec demande d’immatriculation') },
      { item: t('Préparation esthétique / révision'), estimate: '350 – 950 €', note: t('Selon état du véhicule') },
    ],
    warning:
      t('Une voiture de moins de 6 mois ou de moins de 6 000 km est taxée comme une neuve.'),
    typicalDays: t('4 à 8 jours ouvrables'),
  },
  {
    id: 'es-fr',
    from: 'ES',
    to: 'FR',
    keyDocuments: [
      t('Permiso de circulación & Ficha técnica (ITV)'),
      t('Rapport DGT confirmant l’absence de charges ou gages'),
      t('Radiation exportation (baja por exportación)'),
      t('Certificat de conformité '),
      t('Quitus fiscal français + contrôle technique'),
    ],
    costBreakdown: [
      { item: t('Transport camion porte-voiture longue distance'), estimate: '650 – 1 350 €', note: t('Fortement recommandé sur Es → FR') },
      { item: t('Démarches gestoría export ES'), estimate: '90 – 220 €', note: t('Radiation & rapport administratif') },
      { item: t('Contrôle technique & plaques WW'), estimate: '135 – 220 €', note: t('Selon type de véhicule') },
      { item: t('Malus / préparation vente'), estimate: t('Variable'), note: t('À simuler avant réservation') },
    ],
    warning:
      t('Demandez le rapport officiel espagnol avant de payer : il montre si un crédit court encore sur la voiture.'),
    typicalDays: t('10 à 18 jours ouvrables'),
  },
];

