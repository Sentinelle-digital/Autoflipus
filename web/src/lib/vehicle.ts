/** Same fields as `Vehicle` in the Android app: both read and write the same documents. */
export const STATUSES = [
  'TO_CONTACT', 'VISIT_PLANNED', 'NEGOTIATING', 'PURCHASED', 'IN_PREP', 'FOR_SALE', 'SOLD', 'ABANDONED',
] as const;
export type CrmStatus = (typeof STATUSES)[number];

export const STATUS_LABELS: Record<CrmStatus, string> = {
  TO_CONTACT: 'À contacter',
  VISIT_PLANNED: 'Visite prévue',
  NEGOTIATING: 'En négociation',
  PURCHASED: 'Acheté',
  IN_PREP: 'En préparation',
  FOR_SALE: 'En vente',
  SOLD: 'Vendu',
  ABANDONED: 'Abandonné',
};

export const COST_FIELDS = [
  ['travelCost', 'Déplacement'],
  ['transportCost', 'Transport'],
  ['registrationCost', 'Immatriculation'],
  ['inspectionCost', 'Contrôle technique'],
  ['carPassCost', 'Car-Pass'],
  ['repairCost', 'Réparations'],
  ['cleaningCost', 'Nettoyage'],
  ['adminCost', 'Administratif'],
  ['otherCost', 'Autres frais'],
] as const;
export type CostField = (typeof COST_FIELDS)[number][0];

export interface Vehicle extends Partial<Record<CostField, number>> {
  id: string;
  brand: string;
  model: string;
  version?: string;
  year: number;
  mileageKm: number;
  fuel: string;
  gearbox?: string;
  powerHp?: number;
  originCountry: string;
  location?: string;
  sellerType: string;
  askingPrice: number;
  negotiatedPrice: number;
  finalPurchasePrice?: number;
  salePrice?: number;
  resalePrudent?: number;
  resaleRealistic?: number;
  resaleAmbitious?: number;
  sellingFees?: number;
  crmStatus: CrmStatus;
  riskScore: number;
  riskLevel: string;
  vin?: string;
  sourcePlatform?: string;
  listingUrl?: string;
  imageUrl?: string;
  sellerPhone?: string;
  sellerName?: string;
  missingFields?: string[];
  reminderText?: string;
  createdAtMs: number;
}

export type NewVehicle = Omit<Vehicle, 'id' | 'createdAtMs' | 'riskScore' | 'riskLevel'>;

export interface Expense {
  id: string;
  vehicleId: string;
  category: string;
  label: string;
  amount: number;
}

export const vehicleTitle = (v: Pick<Vehicle, 'brand' | 'model' | 'version'>) =>
  [v.brand, v.model, v.version].filter(Boolean).join(' ');

const TEXT_LIMITS: Record<string, number> = {
  brand: 80, model: 80, version: 120, fuel: 40, gearbox: 40, location: 120, vin: 40, sourcePlatform: 80,
  listingUrl: 500, imageUrl: 700, sellerPhone: 40, sellerName: 120, reminderText: 300,
};
const COUNTRIES = ['BE', 'NL', 'LU', 'FR', 'DE', 'ES'];

const between = (value: number, low: number, high: number) => Math.min(high, Math.max(low, Math.round(value) || 0));

/** Values the Firestore rules accept. Empty texts and missing numbers become `undefined`. */
export function cleanFields(fields: Partial<NewVehicle>): Partial<Record<keyof NewVehicle, unknown>> {
  const out: Record<string, unknown> = {};
  for (const [key, value] of Object.entries(fields)) {
    if (key in TEXT_LIMITS) {
      out[key] = String(value ?? '').trim().slice(0, TEXT_LIMITS[key]) || undefined;
    } else if (key === 'year') {
      out.year = between(Number(value), 1950, 2035);
    } else if (key === 'mileageKm') {
      out.mileageKm = between(Number(value), 0, 2_000_000);
    } else if (key === 'powerHp') {
      out.powerHp = between(Number(value), 0, 2500);
    } else if (key === 'originCountry') {
      out.originCountry = COUNTRIES.includes(String(value)) ? value : 'OTHER';
    } else if (key === 'sellerType') {
      out.sellerType = value === 'PRIVATE' || value === 'DEALER' ? value : 'UNKNOWN';
    } else if (key === 'missingFields') {
      out.missingFields = (value as string[] | undefined)?.slice(0, 25);
    } else if (typeof value === 'number') {
      out[key] = Math.max(0, value);
    } else {
      out[key] = value;
    }
  }
  if ('brand' in out) out.brand ??= 'Inconnu';
  if ('model' in out) out.model ??= 'Modèle';
  if ('fuel' in out) out.fuel ??= 'Inconnu';
  return out;
}

/** First verdict of the Android app for a car nobody has checked yet (AntiScamRadarEngine). */
export function firstRisk(vehicle: Pick<NewVehicle, 'vin' | 'originCountry'>, listingText: string) {
  const text = listingText.toLowerCase();
  const has = (words: string[]) => words.some((word) => text.includes(word));
  const flags: { key: string; penalty: number; critical?: boolean; motif: string }[] = [];
  if (!/^[A-HJ-NPR-Z0-9]{17}$/i.test(vehicle.vin?.trim() ?? '')) {
    flags.push({ key: 'vin_invalid', penalty: 15, motif: 'Numéro de châssis (VIN) non communiqué ou au mauvais format (17 caractères).' });
  }
  if (vehicle.originCountry === 'BE' && text.trim() && !has(['car-pass', 'carpass'])) {
    flags.push({ key: 'car_pass_missing', penalty: 15, motif: 'Absence de Car-Pass valide ou rupture suspecte dans le relevé kilométrique.' });
  }
  if (has(['acompte', 'virement avant', 'western union', 'anzahlung'])) {
    flags.push({ key: 'deposit_before_visit', penalty: 30, critical: true, motif: 'Le vendeur réclame un versement ou acompte avant toute inspection physique.' });
  }
  if (has(['transporteur', 'livraison', 'mandataire inconnu', 'shipping'])) {
    flags.push({ key: 'doubtful_delivery', penalty: 25, critical: true, motif: "Proposition d'envoi par transporteur tiers contre paiement préalable." });
  }
  const score = Math.max(0, 90 - flags.reduce((sum, flag) => sum + flag.penalty, 0));
  const high = score < 50 || flags.some((flag) => flag.critical);
  return {
    score,
    level: high ? 'HIGH' : flags.length || score < 78 ? 'MODERATE' : 'LOW',
    recommendation: high ? 'HOLD' : 'VERIFY',
    flags: flags.map((flag) => flag.key),
    motifs: flags.map((flag) => flag.motif),
  };
}

/** Checklist of the Android app; the phone reads these documents. */
export const CHECKLIST: [string, string][] = [
  ['seen_physically', 'Voiture vue en vrai'],
  ['vin_on_vehicle', 'Numéro de châssis vérifié sur la voiture'],
  ['vin_vs_docs', 'Numéro de châssis comparé aux documents'],
  ['car_pass_checked', 'Car-Pass contrôlé'],
  ['registration_checked', 'Carte grise vérifiée'],
  ['seller_identity_checked', 'Identité du vendeur contrôlée'],
  ['history_invoices_checked', 'Historique et factures consultés'],
  ['test_drive_done', 'Essai sur route réalisé'],
  ['independent_inspection', 'Contrôle par un tiers effectué'],
];
