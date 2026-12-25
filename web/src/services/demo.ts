import type { Listing } from '../lib/market';
import type { Expense, Vehicle } from '../lib/vehicle';
import { ServiceError, type Account, type Alert, type Services } from './types';

// Made-up data to look at the screens without an account. Only used by `npm run dev -- --mode demo`.
const query = new URLSearchParams(location.search);
const FREE = query.has('free');
const EMPTY = query.has('empty');

const wait = (ms = 250) => new Promise((done) => setTimeout(done, ms));
const PLACES: [string, string, number, number][] = [
  ['Bruxelles', 'BE', 50.85, 4.35], ['Liège', 'BE', 50.63, 5.57], ['Gent', 'BE', 51.05, 3.72],
  ['Namur', 'BE', 50.47, 4.87], ['Eindhoven', 'NL', 51.44, 5.47], ['Breda', 'NL', 51.59, 4.78],
];
const CARS: [string, string, string, string, string][] = [
  ['Volkswagen', 'Golf', '1.6 TDI Comfortline', 'Diesel', 'Manuelle'],
  ['Volkswagen', 'Golf', '1.4 TSI Highline', 'Essence', 'Automatique'],
  ['Audi', 'A3', 'Sportback 30 TFSI', 'Essence', 'Manuelle'],
];

const listings: Listing[] = Array.from({ length: 24 }, (_, i) => {
  const [brand, model, version, fuel, gearbox] = CARS[i % 5 === 4 ? 2 : i % 3 === 2 ? 1 : 0];
  const [location, country, lat, lon] = PLACES[i % PLACES.length];
  const source = country === 'NL' ? ['marktplaats', 'Marktplaats'] : ['2ememain', '2ememain'];
  return {
    id: `${source[0]}:${i}`, source: source[0], sourceLabel: source[1], url: `https://example.com/${i}`,
    title: `${brand} ${model} ${version}`, brand, model, version, brandKey: brand.toLowerCase(),
    modelKey: model.toLowerCase(), year: 2016 + (i % 4), mileageKm: 92000 + i * 4100,
    price: i === 7 ? null : 13900 - (i % 6) * 640 + (i % 4) * 350, fuel, gearbox, powerHp: 115,
    country, location, lat: i % 7 === 6 ? null : lat, lon: i % 7 === 6 ? null : lon,
    sellerType: i % 2 ? 'DEALER' : 'PRIVATE', imageUrl: `https://example.com/car${i % 3}.webp`,
    description: i === 3 ? 'Acompte demandé pour réserver la voiture.' : 'Carnet complet, deux clés, Car-Pass disponible.',
  };
});

let vehicles: Vehicle[] = EMPTY ? [] : [
  { id: 'a', brand: 'BMW', model: '118d', version: 'M Sport', year: 2018, mileageKm: 121000, fuel: 'Diesel', gearbox: 'Automatique', originCountry: 'BE', sellerType: 'PRIVATE', askingPrice: 14500, negotiatedPrice: 13400, finalPurchasePrice: 13200, repairCost: 480, cleaningCost: 120, resaleRealistic: 16490, crmStatus: 'FOR_SALE', riskScore: 75, riskLevel: 'MODERATE', location: 'Liège', imageUrl: 'https://example.com/car1.webp', createdAtMs: 3 },
  { id: 'b', brand: 'Volkswagen', model: 'Golf', version: '1.0 TSI', year: 2019, mileageKm: 64000, fuel: 'Essence', gearbox: 'Manuelle', originCountry: 'NL', sellerType: 'DEALER', askingPrice: 11900, negotiatedPrice: 11050, resaleRealistic: 13490, transportCost: 250, inspectionCost: 130, crmStatus: 'NEGOTIATING', riskScore: 75, riskLevel: 'MODERATE', location: 'Breda', listingUrl: 'https://example.com/golf', imageUrl: 'https://example.com/car0.webp', createdAtMs: 5 },
  { id: 'd', brand: 'Audi', model: 'Q8', version: '50 TDI', year: 2020, mileageKm: 88000, fuel: 'Diesel', originCountry: 'BE', sellerType: 'DEALER', askingPrice: 45900, negotiatedPrice: 43150, repairCost: 850, resaleRealistic: 50490, crmStatus: 'TO_CONTACT', riskScore: 75, riskLevel: 'MODERATE', location: 'Gent', listingUrl: 'https://example.com/q8', imageUrl: 'https://example.com/car2.webp', createdAtMs: 4 },
  { id: 'c', brand: 'Peugeot', model: '208', year: 2017, mileageKm: 98000, fuel: 'Essence', originCountry: 'BE', sellerType: 'PRIVATE', askingPrice: 7900, negotiatedPrice: 7300, finalPurchasePrice: 7200, repairCost: 310, salePrice: 8900, crmStatus: 'SOLD', riskScore: 90, riskLevel: 'LOW', createdAtMs: 1 },
];
let expenses: Expense[] = EMPTY ? [] : [{ id: 'e1', vehicleId: 'a', category: 'Autre', label: 'Pneus avant', amount: 190 }];
let alerts: Alert[] = EMPTY ? [] : [
  { id: 1, name: 'Golf jusqu’à 12 000 €', query: 'golf', countries: ['BE'], min_price: null, max_price: 12000, min_year: 2016, max_mileage_km: 150000, fuel: '', gearbox: '', enabled: true },
];

let account: Account | null = query.has('signedout')
  ? null
  : { uid: 'demo', name: 'Alex', email: 'alex@example.com', emailVerified: !query.has('unverified') };
let settings = { displayName: 'Alex', defaultMarket: 'BE', targetMarginPercent: 15 };
const listeners = new Set<() => void>();
const changed = () => listeners.forEach((listener) => listener());
function watch(run: () => void) {
  listeners.add(run);
  queueMicrotask(run);
  return () => void listeners.delete(run);
}
const enter = async () => {
  await wait();
  account = { uid: 'demo', name: 'Alex', email: 'alex@example.com', emailVerified: true };
  changed();
};

let searches = 0;
export const services: Services = {
  watchAccount: (onChange) => watch(() => onChange(account)),
  signInWithGoogle: enter,
  async signIn(_, password) {
    if (password === 'wrong') throw Object.assign(new Error(), { code: 'auth/invalid-credential' });
    await enter();
  },
  signUp: enter,
  resetPassword: () => wait().then(() => undefined),
  sendVerification: () => wait().then(() => undefined),
  refreshAccount: enter,
  async signOut() {
    account = null;
    changed();
  },
  confirmIdentity: () => wait().then(() => undefined),
  usesPassword: () => query.has('password'),
  async deleteAccount() {
    account = null;
    changed();
  },
  entitlement: async () =>
    query.has('unverified')
      ? { plan: 'FREE', needsEmail: true }
      : FREE
        ? { plan: 'FREE' }
        : { plan: 'PRO', trialEndsAt: Date.now() + 9 * 864e5, trialOpenEnded: true },
  watchSettings: (onChange) => watch(() => onChange(settings)),
  async saveSettings(next) {
    settings = next;
    changed();
  },
  watchVehicles: (onChange) => watch(() => onChange([...vehicles].sort((a, b) => b.createdAtMs - a.createdAtMs))),
  watchExpenses: (onChange) => watch(() => onChange([...expenses])),
  async addVehicle(vehicle) {
    const id = `n${vehicles.length}`;
    vehicles = [{ ...vehicle, id, riskScore: 75, riskLevel: 'MODERATE', createdAtMs: Date.now() }, ...vehicles];
    changed();
    return id;
  },
  async updateVehicle(id, fields) {
    vehicles = vehicles.map((vehicle) => (vehicle.id === id ? { ...vehicle, ...fields } : vehicle));
    changed();
  },
  async deleteVehicle(id) {
    vehicles = vehicles.filter((vehicle) => vehicle.id !== id);
    changed();
  },
  async addExpense(vehicleId, label, amount) {
    expenses = [...expenses, { id: `e${Date.now()}`, vehicleId, category: 'Autre', label, amount }];
    changed();
  },
  async deleteExpense(id) {
    expenses = expenses.filter((expense) => expense.id !== id);
    changed();
  },
  async search(filters) {
    await wait(700);
    if (query.has('offline')) throw new ServiceError('unreachable');
    if (FREE && ++searches > 5) throw new ServiceError('daily_searches_reached');
    const items = listings.filter(
      (item) =>
        item.title.toLowerCase().includes(filters.q.toLowerCase()) &&
        (!filters.country || item.country === filters.country) &&
        (!filters.maxPrice || (item.price ?? Infinity) <= filters.maxPrice),
    );
    return {
      items: FREE ? items.slice(0, 10) : items, total: items.length, plan: FREE ? 'FREE' : 'PRO',
      searches_left: FREE ? 5 - searches : null,
      sources: [
        { source: '2ememain', label: '2ememain', status: 'ok', count: 16 },
        { source: 'marktplaats', label: 'Marktplaats', status: 'ok', count: 8 },
        { source: 'viabovag', label: 'viaBOVAG', status: 'busy', count: 0 },
      ],
    };
  },
  alerts: async () => alerts,
  alertEvents: async () =>
    EMPTY ? [] : [{ id: 1, title: 'Volkswagen Golf 1.6 TDI', listing_url: 'https://example.com/1', price: 11200, image_url: 'https://example.com/car0.webp', year: 2018, mileage_km: 98000, created_at: new Date().toISOString() }],
  async createAlert(filters, name) {
    if (FREE) throw new ServiceError('plan_upgrade_required');
    alerts = [...alerts, {
      id: alerts.length + 2, name, query: filters.q, countries: filters.country ? [filters.country] : [],
      min_price: filters.minPrice ?? null, max_price: filters.maxPrice ?? null, min_year: filters.minYear ?? null,
      max_mileage_km: filters.maxMileage ?? null, fuel: filters.fuel, gearbox: filters.gearbox, enabled: true,
    }];
  },
  async setAlert(id, enabled) {
    alerts = alerts.map((alert) => (alert.id === id ? { ...alert, enabled } : alert));
  },
  async deleteAlert(id) {
    alerts = alerts.filter((alert) => alert.id !== id);
  },
};
