import { ASSETS } from './assets';
import type { MarketCode } from './markets';

export type VehicleCategory = 'SUV' | 'Compacte sportive' | 'Break premium';

export interface DemoListing {
  id: string;
  title: string;
  brand: string;
  model: string;
  year: number;
  mileageKm: number;
  fuel: string;
  transmission: string;
  powerHp: number;
  category: VehicleCategory;
  market: MarketCode;
  city: string;
  sourceLabel: string;
  askPrice: number;
  estimatedResale: number;
  estimatedImportFees: number;
  estimatedPrepFees: number;
  riskScore: number; // 0 (risque faible) à 100 (risque élevé)
  riskLabel: 'Faible' | 'Modéré' | 'Vigilance';
  image: string;
  imageAlt: string;
  signals: { label: string; level: 'ok' | 'check' | 'warn'; detail: string }[];
}

/**
 * Données explicitement fictives utilisées uniquement pour illustrer les écrans de démonstration.
 */
export const DEMO_LISTINGS: DemoListing[] = [
  {
    id: 'demo-suv-de',
    title: 'Audi Q8 55 TFSI Quattro S-Line',
    brand: 'Audi',
    model: 'Q8',
    year: 2021,
    mileageKm: 58400,
    fuel: 'Essence mild-hybrid',
    transmission: 'Automatique',
    powerHp: 340,
    category: 'SUV',
    market: 'DE',
    city: 'Düsseldorf',
    sourceLabel: 'Annonce exemple importée',
    askPrice: 54900,
    estimatedResale: 62800,
    estimatedImportFees: 1450,
    estimatedPrepFees: 1150,
    riskScore: 18,
    riskLabel: 'Faible',
    image: ASSETS.demoSuv,
    imageAlt: 'SUV haut de gamme gris anthracite dans un studio béton minimaliste',
    signals: [
      {
        label: 'Cohérence prix / marché',
        level: 'ok',
        detail: 'Écart de 12,5 % sous la médiane régionale observée dans cet exemple fictif.',
      },
      {
        label: 'Historique constructeur',
        level: 'ok',
        detail: 'Mention de révisions annuelles. Demander les factures datées avant réservation.',
      },
      {
        label: 'Papiers d’exportation',
        level: 'check',
        detail: 'Confirmer la présence des Teil I / Teil II originaux et du COC européen.',
      },
      {
        label: 'TVA récupérable',
        level: 'check',
        detail: 'Faire préciser si la vente s’effectue sous régime marge ou TVA apparente.',
      },
    ],
  },
  {
    id: 'demo-hatch-nl',
    title: 'Volkswagen Golf R 2.0 TSI 4Motion',
    brand: 'Volkswagen',
    model: 'Golf R',
    year: 2020,
    mileageKm: 64200,
    fuel: 'Essence',
    transmission: 'DSG7',
    powerHp: 300,
    category: 'Compacte sportive',
    market: 'NL',
    city: 'Eindhoven',
    sourceLabel: 'Annonce exemple importée',
    askPrice: 28900,
    estimatedResale: 34200,
    estimatedImportFees: 980,
    estimatedPrepFees: 820,
    riskScore: 32,
    riskLabel: 'Modéré',
    image: ASSETS.demoHatch,
    imageAlt: 'Compacte sportive gris ardoise dans un showroom architectural sombre',
    signals: [
      {
        label: 'Usure pneumatiques / freins',
        level: 'check',
        detail: 'Véhicule sportif : contrôler les relevés d’épaisseur et la géométrie.',
      },
      {
        label: 'Cohérence kilométrique',
        level: 'ok',
        detail: 'Demander l’extrait officiel d’enregistrement kilométrique néerlandais.',
      },
      {
        label: 'Prix export hors BPM',
        level: 'warn',
        detail: 'Vérifier par écrit que le montant affiché correspond bien au prix export net.',
      },
      {
        label: 'Modifications éventuelles',
        level: 'check',
        detail: 'Valider la conformité d’origine (échappement, cartographie, suspensions).',
      },
    ],
  },
  {
    id: 'demo-touring-lu',
    title: 'Audi RS6 Avant Performance',
    brand: 'Audi',
    model: 'RS6 Avant',
    year: 2022,
    mileageKm: 39800,
    fuel: 'Essence V8',
    transmission: 'Tiptronic',
    powerHp: 600,
    category: 'Break premium',
    market: 'LU',
    city: 'Esch-sur-Alzette',
    sourceLabel: 'Annonce exemple importée',
    askPrice: 92500,
    estimatedResale: 103900,
    estimatedImportFees: 1650,
    estimatedPrepFees: 1450,
    riskScore: 22,
    riskLabel: 'Faible',
    image: ASSETS.demoTouring,
    imageAlt: 'Break sportif noir obsidienne photographié au crépuscule devant un pavillon béton',
    signals: [
      {
        label: 'Historique de carrosserie',
        level: 'check',
        detail: 'Relever les épaisseurs de peinture sur les ailes avant et le hayon arrière.',
      },
      {
        label: 'Provenance locale',
        level: 'ok',
        detail: 'Trajet logistique court depuis le Luxembourg vers la Belgique ou la France.',
      },
      {
        label: 'Équipement freinage',
        level: 'check',
        detail: 'Vérifier le coût de remplacement éventuel des disques et plaquettes.',
      },
      {
        label: 'Garantie constructeur',
        level: 'ok',
        detail: 'Confirmer le maintien du contrat d’entretien ou extension active.',
      },
    ],
  },
];

export interface NegotiationTemplate {
  id: string;
  label: string;
  tone: string;
  fr: string;
  nl: string;
}

export const NEGOTIATION_TEMPLATES: NegotiationTemplate[] = [
  {
    id: 'first-contact',
    label: 'Premier contact',
    tone: 'Courtois et direct',
    fr: 'Bonjour, je suis acheteur professionnel et intéressé par votre Volkswagen Golf R 2020 (64 200 km). Pouvez-vous me confirmer la disponibilité, le prix export net ainsi que la présence du carnet d’entretien complet et du COC ?',
    nl: 'Goedendag, ik ben een professionele inkoper en heb interesse in uw Volkswagen Golf R uit 2020 (64.200 km). Kunt u bevestigen of de wagen beschikbaar is, wat de netto exportprijs is en of het volledige onderhoudsboekje en het COC aanwezig zijn?',
  },
  {
    id: 'price-offer',
    label: 'Proposition chiffrée',
    tone: 'Structuré et ferme',
    fr: 'Merci pour ces précisions et l’envoi des documents. Compte tenu des frais de rapatriement et de remise en état esthétique, je peux m’engager rapidement à 27 400 € avec enlèvement sous 5 jours ouvrables après contrôle sur place.',
    nl: 'Bedankt voor de toelichting en de documenten. Rekening houdend met de transportkosten en het rijklaar maken kan ik snel toezeggen aan € 27.400, met ophaling binnen 5 werkdagen na bezichtiging ter plaatse.',
  },
  {
    id: 'verification',
    label: 'Demande de preuves',
    tone: 'Prudent et précis',
    fr: 'Avant de planifier mon déplacement, pourriez-vous me transmettre une photo du numéro de châssis (VIN), du dernier contrôle technique ainsi qu’une brève vidéo à froid du démarrage ?',
    nl: 'Voor ik mijn verplaatsing inplan, kunt u mij een foto bezorgen van het chassisnummer (VIN), het laatste keuringsverslag en een korte video van een koude start?',
  },
];

export interface StockItem {
  id: string;
  vehicle: string;
  market: MarketCode;
  status: 'En sourcing' | 'En préparation' | 'En vente' | 'Vendu';
  buyPrice: number;
  expenses: number;
  targetPrice: number;
  note: string;
  updatedAt: string;
}

export const DEMO_STOCK_ITEMS: StockItem[] = [
  {
    id: 'AF-204',
    vehicle: 'Audi Q8 55 TFSI Quattro (2021)',
    market: 'DE',
    status: 'En préparation',
    buyPrice: 54900,
    expenses: 2600,
    targetPrice: 62800,
    note: 'Polissage léger prévu et montage du dossier d’immatriculation.',
    updatedAt: 'Exemple · Jour J-2',
  },
  {
    id: 'AF-205',
    vehicle: 'Volkswagen Golf R 2.0 TSI (2020)',
    market: 'NL',
    status: 'En sourcing',
    buyPrice: 28900,
    expenses: 1800,
    targetPrice: 34200,
    note: 'En attente de confirmation écrite du prix export hors BPM.',
    updatedAt: 'Exemple · Jour J-1',
  },
  {
    id: 'AF-198',
    vehicle: 'Audi RS6 Avant Performance (2022)',
    market: 'LU',
    status: 'En vente',
    buyPrice: 92500,
    expenses: 3100,
    targetPrice: 103900,
    note: 'Photos studio réalisées. Deux visites qualifiées planifiées.',
    updatedAt: 'Exemple · En ligne',
  },
  {
    id: 'AF-191',
    vehicle: 'BMW 320d Touring M Sport (2020)',
    market: 'BE',
    status: 'Vendu',
    buyPrice: 24800,
    expenses: 1350,
    targetPrice: 29400,
    note: 'Dossier archivé et facture d’export classée dans le portefeuille.',
    updatedAt: 'Exemple · Clôturé',
  },
];

export interface WatchlistAlert {
  id: string;
  name: string;
  criteria: string;
  markets: MarketCode[];
  channel: string;
  mode: 'Local (Gratuit)' | 'Serveur FCM (Pro)';
}

export const DEMO_WATCHLISTS: WatchlistAlert[] = [
  {
    id: 'w1',
    name: 'Compactes sportives < 70 000 km',
    criteria: 'Essence · 2019–2023 · Max 32 000 €',
    markets: ['BE', 'NL', 'DE'],
    channel: 'Notification mobile',
    mode: 'Serveur FCM (Pro)',
  },
  {
    id: 'w2',
    name: 'SUV familiaux hybrides',
    criteria: 'Hybride · Boîte auto · Max 55 000 €',
    markets: ['DE', 'LU'],
    channel: 'Suivi dans l’application',
    mode: 'Local (Gratuit)',
  },
  {
    id: 'w3',
    name: 'Breaks premium première main',
    criteria: 'Diesel / Essence · < 80 000 km',
    markets: ['FR', 'BE', 'ES'],
    channel: 'Veille planifiée',
    mode: 'Serveur FCM (Pro)',
  },
];
