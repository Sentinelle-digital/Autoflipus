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
  label: string;
  taxFocus: string;
  keyDocuments: string[];
  costBreakdown: { item: string; estimate: string; note: string }[];
  warning: string;
  typicalDays: string;
}

export const IMPORT_EXPORT_STEPS: ImportStep[] = [
  {
    step: '01',
    title: 'Qualification vendeur & régime fiscal',
    duration: 'Jour 0',
    summary:
      'Avant de réserver ou de verser un acompte, validez l’identité du vendeur, la nature juridique de la transaction et le statut TVA exact.',
    checks: [
      'Facture sous régime TVA sur marge (particulier / négociant) ou HT intra-UE',
      'Vérification numéro de TVA intracommunautaire (VIES) pour pros',
      'Contrôle écrit du prix export net (notamment hors BPM aux Pays-Bas)',
    ],
  },
  {
    step: '02',
    title: 'Contrôle documentaire & numéro VIN',
    duration: 'Jour 1–2',
    summary:
      'Chaque pays possède ses certificats d’origine. Un seul document manquant peut bloquer l’immatriculation pendant plusieurs semaines.',
    checks: [
      'Photo lisible du certificat d’immatriculation complet (Teil I & II, carte grise, kenteken)',
      'Certificat de conformité européen (COC) et dernier contrôle technique / TÜV',
      'Recoupement kilométrique (Car-Pass BE, NAP NL, HistoVec FR, rapport DGT ES)',
    ],
  },
  {
    step: '03',
    title: 'Paiement sécurisé & logistique de sortie',
    duration: 'Jour 3–5',
    summary:
      'Intégrez dès le départ le choix entre rapatriement par camion porte-voiture et plaques transit temporaires assurées.',
    checks: [
      'Virement bancaire SEPA instantané ou classique vérifié (pas d’espèces hors plafond légal)',
      'Plaques export / transit (Zoll, Kurzzeitkennzeichen, WW) ou transporteur assuré CMR',
      'État des lieux photo/vidéo contradictoire au chargement (rayures, jantes, clés, accessoires)',
    ],
  },
  {
    step: '04',
    title: 'Dédouanement, quitus & conformité locale',
    duration: 'Jour 6–10',
    summary:
      'Une fois le véhicule arrivé dans le pays de revente, bouclez le volet fiscal et technique pour sécuriser la revente.',
    checks: [
      'Intra-UE : vignette E705 (BE) ou quitus fiscal (FR) selon le pays de destination',
      'Hors UE : déclaration douanière, droits de douane, TVA d’importation et réception',
      'Vérification norme Euro & accès LEZ / ZFE / Umweltplakette avant publication',
    ],
  },
  {
    step: '05',
    title: 'Préparation, valorisation & mise en stock',
    duration: 'Jour 10–14',
    summary:
      'Centralisez chaque facture (transport, detailing, pneus, contrôle) dans votre dossier véhicule pour connaître la marge nette réelle.',
    checks: [
      'Enregistrement des dépenses réelles face au plafond d’achat initial',
      'Passage contrôle technique vente + documentation Car-Pass / historique prête',
      'Archivage complet des justificatifs et export CSV comptable',
    ],
  },
];

export const CORRIDOR_GUIDES: CorridorGuide[] = [
  {
    id: 'de-be',
    from: 'DE',
    to: 'BE',
    label: 'Allemagne → Belgique',
    taxFocus: 'Intra-UE · Contrôler MwSt. ausweisbar vs §25a (marge)',
    keyDocuments: [
      'Zulassungsbescheinigung Teil I & Teil II (originaux)',
      'Certificat de conformité européen (COC)',
      'Facture ou contrat d’achat avec mentions TVA',
      'Vignette douanière belge E705 (déclaration à l’entrée)',
      'Contrôle technique belge avant immatriculation / revente',
    ],
    costBreakdown: [
      { item: 'Plaques transit / Zoll ou transport camion', estimate: '220 – 750 €', note: 'Selon distance et assurance' },
      { item: 'Démarche E705 & préparation dossier', estimate: '0 – 120 €', note: 'Frais éventuels de mandataire' },
      { item: 'Contrôle technique & demande immat.', estimate: '80 – 160 €', note: 'Variable selon région' },
      { item: 'Remise en état / préparation vente', estimate: '400 – 1 200 €', note: 'À ajuster après inspection' },
    ],
    warning:
      'Toujours vérifier que le véhicule ne présente pas d’antécédent d’accident mal déclaré et que les deux volets Teil I et Teil II sont présents.',
    typicalDays: '6 à 12 jours ouvrables',
  },
  {
    id: 'nl-fr',
    from: 'NL',
    to: 'FR',
    label: 'Pays-Bas → France',
    taxFocus: 'Intra-UE · Distinguer prix TTC local et prix export net hors BPM',
    keyDocuments: [
      'Kentekencard + déclaration de radiation export (uitvoerverklaring)',
      'Relevé kilométrique néerlandais (NAP / RDW)',
      'Certificat de conformité (COC)',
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
      'Ne jamais confondre un tarif affiché hors BPM réservé à l’export avec un prix marché intérieur. Toujours calculer le malus éventuel avant offre.',
    typicalDays: '7 à 14 jours ouvrables',
  },
  {
    id: 'lu-be',
    from: 'LU',
    to: 'BE',
    label: 'Luxembourg → Belgique',
    taxFocus: 'Intra-UE · Vérifier le seuil 6 mois / 6 000 km (TVA neuf)',
    keyDocuments: [
      'Certificat d’immatriculation luxembourgeois complet (parties grise et jaune)',
      'Attestation de mise hors circulation pour l’export',
      'Certificat de conformité européen (COC)',
      'Facture détaillant la mention TVA ou régime marge',
      'Vignette E705 et passage contrôle technique BE',
    ],
    costBreakdown: [
      { item: 'Transport / rapatriement court trajet', estimate: '120 – 380 €', note: 'Proximité frontalière' },
      { item: 'Formalités administratives & E705', estimate: '0 – 90 €', note: 'Rapide si dossier complet' },
      { item: 'Contrôle technique belge', estimate: '80 – 150 €', note: 'Avec demande d’immatriculation' },
      { item: 'Préparation esthétique / révision', estimate: '350 – 950 €', note: 'Selon état du véhicule' },
    ],
    warning:
      'Sur les véhicules luxembourgeois très récents, contrôler impérativement le cumul âge/kilométrage pour éviter une taxation TVA de véhicule neuf.',
    typicalDays: '4 à 8 jours ouvrables',
  },
  {
    id: 'es-fr',
    from: 'ES',
    to: 'FR',
    label: 'Espagne → France',
    taxFocus: 'Intra-UE · Vérifier l’absence de réserve de propriété (DGT)',
    keyDocuments: [
      'Permiso de circulación & Ficha técnica (ITV)',
      'Rapport DGT confirmant l’absence de charges ou gages',
      'Radiation exportation (baja por exportación)',
      'Certificat de conformité (COC)',
      'Quitus fiscal français + contrôle technique',
    ],
    costBreakdown: [
      { item: 'Transport camion porte-voiture longue distance', estimate: '650 – 1 350 €', note: 'Fortement recommandé sur Es → FR' },
      { item: 'Démarches gestoría export ES', estimate: '90 – 220 €', note: 'Radiation & rapport administratif' },
      { item: 'Contrôle technique & plaques WW', estimate: '135 – 220 €', note: 'Selon type de véhicule' },
      { item: 'Malus / préparation vente', estimate: 'Variable', note: 'À simuler avant réservation' },
    ],
    warning:
      'Toujours commander le rapport administratif espagnol avant paiement afin d’écarter toute « reserva de dominio » (financement non levé).',
    typicalDays: '10 à 18 jours ouvrables',
  },
];

export const TAX_REGIMES = [
  {
    title: 'TVA sur marge (occasion)',
    tag: 'Intra-UE standard',
    description:
      'Appliquée lorsqu’un véhicule d’occasion a été acquis auprès d’un particulier ou d’un professionnel lui-même soumis au régime de la marge. La TVA est calculée uniquement sur la différence entre prix de revente et prix d’achat.',
    caveat: 'Aucune TVA récupérable à faire apparaître séparément sur facture.',
  },
  {
    title: 'Achat HT / TVA apparente',
    tag: 'B2B intracommunautaire',
    description:
      'Possible entre professionnels disposant d’un numéro de TVA intracommunautaire valide (contrôlé via VIES) pour un véhicule déductible (ex. fin de leasing, flotte).',
    caveat: 'Exige les preuves de sortie et de transport hors du pays vendeur.',
  },
  {
    title: 'Importation hors UE',
    tag: 'Douane & TVA',
    description:
      'Tout véhicule provenant de hors Union européenne (ex. Suisse, UK, USA, Japon) entraîne des droits de douane, la TVA à l’importation, une déclaration douanière et souvent une homologation individuelle.',
    caveat: 'Les barèmes changent selon l’origine et la motorisation : validation pro requise.',
  },
];
