import { COST_FIELDS, type Expense, type Vehicle } from './vehicle';

// Same rules as ProfitabilityEngine and ImportCostEstimator in the Android app: a car must show the
// same margin on the phone and here.

export function retailPrice(raw: number): number {
  if (raw <= 0) return 0;
  if (raw < 3000) return Math.max(500, Math.max(6, Math.round(raw / 100)) * 100 - 10);
  const step = Math.max(6, Math.round(raw / 500));
  return Math.max(1000, step * 500 - (step % 2 === 0 ? 100 : 10));
}

export function prepReserve(askingPrice: number, country = 'BE'): number {
  if (askingPrice <= 0) return 0;
  const base = askingPrice < 5000 ? 350 : askingPrice < 12000 ? 500 : askingPrice <= 25000 ? 650 : 850;
  return base + (country === 'DE' || country === 'NL' ? 150 : 0);
}

/** Price to offer first: 6 to 8 % below the asking price, never above it. */
export function firstOffer(askingPrice: number): number {
  if (askingPrice <= 0) return 0;
  const factor = askingPrice < 5000 ? 0.92 : askingPrice <= 15000 ? 0.93 : 0.94;
  return Math.min(askingPrice, Math.max(300, Math.round((askingPrice * factor) / 50) * 50));
}

export function suggestDeal(askingPrice: number, marginPercent = 15, country = 'BE') {
  const offer = firstOffer(askingPrice);
  const fees = prepReserve(askingPrice, country);
  if (askingPrice <= 0) return { offer: 0, fees: 0, resale: 0, ceiling: 0 };
  const wanted = Math.max(800, (offer + fees) * (Math.min(50, Math.max(5, marginPercent)) / 100));
  const raw = offer + fees + wanted;
  let resale = retailPrice(raw);
  if (resale < raw - 150) resale = retailPrice(raw + 450);
  const ceiling = Math.min(askingPrice, Math.floor(Math.max(0, resale - fees - wanted) / 50) * 50);
  return { offer, fees, resale, ceiling };
}

export interface Report {
  purchase: number;
  costs: number;
  total: number;
  prudent: { price: number; margin: number };
  realistic: { price: number; margin: number };
  ambitious: { price: number; margin: number };
  /** Real margin once the car is sold at a known price. */
  sold?: number;
  roiPercent: number;
}

export function report(vehicle: Vehicle, expenses: Expense[] = []): Report {
  const purchase = vehicle.finalPurchasePrice || vehicle.negotiatedPrice || vehicle.askingPrice;
  const costs =
    COST_FIELDS.reduce((sum, [field]) => sum + (vehicle[field] ?? 0), 0) +
    expenses.reduce((sum, expense) => sum + Math.max(0, expense.amount), 0);
  const total = purchase + costs;
  const realistic =
    vehicle.resaleRealistic ||
    (vehicle.askingPrice > 0 ? suggestDeal(vehicle.askingPrice, 15, vehicle.originCountry).resale : total);
  const scenario = (price: number) => ({ price, margin: price - total - (vehicle.sellingFees ?? 0) });
  const result = {
    purchase,
    costs,
    total,
    prudent: scenario(vehicle.resalePrudent || retailPrice(realistic * 0.94)),
    realistic: scenario(realistic),
    ambitious: scenario(vehicle.resaleAmbitious || retailPrice(realistic * 1.06)),
    sold: vehicle.crmStatus === 'SOLD' && vehicle.salePrice ? scenario(vehicle.salePrice).margin : undefined,
  };
  const margin = result.sold ?? result.realistic.margin;
  return { ...result, roiPercent: total > 0 ? (margin / total) * 100 : 0 };
}

// Kilometres by road between the main car markets, and the paperwork on arrival.
const ROAD_KM: Record<string, number> = {
  'BE-NL': 200, 'BE-LU': 220, 'BE-FR': 320, 'BE-DE': 450, 'BE-ES': 1500, 'LU-NL': 400, 'FR-NL': 500, 'DE-NL': 400,
  'ES-NL': 1800, 'FR-LU': 350, 'DE-LU': 300, 'ES-LU': 1400, 'DE-FR': 600, 'ES-FR': 1000, 'DE-ES': 1900,
  'BE-IT': 1000, 'IT-NL': 1100, 'IT-LU': 750, 'FR-IT': 850, 'DE-IT': 900, 'ES-IT': 1500,
  'AT-BE': 1100, 'AT-NL': 1150, 'AT-LU': 900, 'AT-FR': 1200, 'AT-DE': 600, 'AT-ES': 2300,
  'BE-PT': 2050, 'NL-PT': 2250, 'LU-PT': 2050, 'FR-PT': 1750, 'DE-PT': 2600, 'ES-PT': 630,
};
const ARRIVAL: Record<string, number> = { BE: 130, NL: 110, LU: 150, FR: 80, DE: 110, ES: 250 };

/** What the tax office of the arrival country adds and nobody can compute without the CO₂ figure. */
export type LocalTax = 'BPM' | 'Malus écologique (import)' | 'Impuesto de matriculación';

export interface ImportCosts {
  transport: number;
  inspection: number;
  /** Only for a nearly new car: its VAT is paid where it arrives. */
  vat: number;
  tax?: LocalTax;
}

const VAT: Record<string, number> = { BE: 21, FR: 20, NL: 21, DE: 19, LU: 17, ES: 21 };

/** Costs of bringing in a car bought in another country. */
export function importCosts(
  from: string, to: string, car: { year?: number; mileageKm?: number; price?: number | null } = {}, thisYear = new Date().getFullYear(),
): ImportCosts {
  const road = ROAD_KM[[from, to].sort().join('-')];
  if (from === to || !road) return { transport: 0, inspection: 0, vat: 0 };
  const { year = 0, mileageKm = 0 } = car;
  const age = year >= 1950 && year <= thisYear ? thisYear - year : -1;
  const isNew = mileageKm > 0 && ((age === 0 && mileageKm < 6000) || ((age === 0 || age === 1) && mileageKm < 1000));
  const tax: LocalTax | undefined =
    to === 'NL' && age < 18 ? 'BPM' : to === 'FR' ? 'Malus écologique (import)' : to === 'ES' ? 'Impuesto de matriculación' : undefined;
  return {
    transport: Math.round(Math.max(250, road * 0.8) / 10) * 10,
    // France asks for no inspection before four years.
    inspection: to === 'FR' && age >= 0 && age <= 3 ? 0 : (ARRIVAL[to] ?? 0),
    vat: isNew ? ((car.price ?? 0) * (VAT[to] ?? 21)) / 100 : 0,
    tax,
  };
}

export function importCost(...args: Parameters<typeof importCosts>): number {
  const { transport, inspection, vat } = importCosts(...args);
  return transport + inspection + vat;
}
