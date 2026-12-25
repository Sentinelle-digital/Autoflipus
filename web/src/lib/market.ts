import { firstOffer, importCost, prepReserve } from './profit';

export interface Listing {
  id: string;
  source: string;
  sourceLabel: string;
  url: string;
  title: string;
  brand: string;
  model: string;
  version: string;
  brandKey: string;
  modelKey: string;
  year: number;
  mileageKm: number;
  price: number | null;
  fuel: string;
  gearbox: string;
  powerHp: number;
  country: string;
  location: string;
  lat: number | null;
  lon: number | null;
  sellerType: string;
  imageUrl: string;
  description: string;
}

export interface MarketView {
  median: number;
  peers: Listing[];
  /** Percent below the usual price; negative when the car is dearer. */
  below: number;
  /** What could be left after the first offer, preparation and import. */
  margin: number;
}

export function median(values: number[]): number {
  const sorted = [...values].sort((a, b) => a - b);
  const mid = Math.floor(sorted.length / 2);
  return sorted.length % 2 ? sorted[mid] : (sorted[mid - 1] + sorted[mid]) / 2;
}

/** Rules of CommercialOpportunityEngine in the Android app. */
export function comparable(target: Listing, other: Listing): boolean {
  if (!target.price || !other.price) return false;
  if (!target.brandKey || !target.modelKey) return false;
  if (target.brandKey !== other.brandKey || target.modelKey !== other.modelKey) return false;
  if (!target.year || !other.year || Math.abs(target.year - other.year) > 2) return false;
  if (
    target.mileageKm && other.mileageKm &&
    Math.abs(target.mileageKm - other.mileageKm) > Math.max(40_000, target.mileageKm * 0.35)
  ) return false;
  if (target.fuel && other.fuel && target.fuel !== other.fuel) return false;
  if (target.gearbox && other.gearbox && target.gearbox !== other.gearbox) return false;
  return !(
    target.powerHp && other.powerHp &&
    Math.abs(target.powerHp - other.powerHp) > Math.max(20, target.powerHp * 0.2)
  );
}

/** The usual price needs three similar adverts in the resale country, else nothing is claimed. */
export function marketView(target: Listing, pool: Listing[], market: string): MarketView | undefined {
  if (!target.price) return undefined;
  const seen = new Set([target.url]);
  const peers = pool.filter((other) => {
    if (other.id === target.id || other.country !== market || !comparable(target, other)) return false;
    // The same car is often on two sites: one advert is enough.
    const car = `${other.year}|${other.mileageKm}|${other.price}`;
    const own = `${target.year}|${target.mileageKm}|${target.price}`;
    if ((other.mileageKm && (seen.has(car) || car === own)) || seen.has(other.url)) return false;
    seen.add(car);
    seen.add(other.url);
    return true;
  });
  if (peers.length < 3) return undefined;
  const usual = median(peers.map((peer) => peer.price!));
  const costs = prepReserve(target.price, target.country) + importCost(target.country, market, target);
  return {
    median: usual,
    peers,
    below: ((usual - target.price) / usual) * 100,
    margin: usual - firstOffer(target.price) - costs,
  };
}

export interface Place {
  lat: number;
  lon: number;
}

/** Straight-line distance in km. */
export function distanceKm(from: Place, listing: Pick<Listing, 'lat' | 'lon'>): number | undefined {
  if (listing.lat == null || listing.lon == null) return undefined;
  const rad = Math.PI / 180;
  const a =
    Math.sin(((listing.lat - from.lat) * rad) / 2) ** 2 +
    Math.cos(from.lat * rad) * Math.cos(listing.lat * rad) * Math.sin(((listing.lon - from.lon) * rad) / 2) ** 2;
  return 12742 * Math.asin(Math.sqrt(a));
}

const WARNING_WORDS: [string, string[]][] = [
  ['Acompte ou paiement demandé avant visite', ['acompte', 'virement avant', 'western union', 'moneygram', 'anzahlung', 'aanbetaling', 'vorkasse']],
  ['Paiement hors circuit traçable', ['crypto', 'bitcoin', 'usdt', 'paysafecard', 'mandat cash', 'espèces uniquement', 'alleen contant']],
  ["Livraison ou transport payé d'avance", ['transporteur', 'shipping', "livraison payée d'avance", 'paiement avant livraison', 'livraison avant paiement']],
  ["Refus de visite ou d'essai", ['pas de visite', 'sans visite', "pas d'essai", 'geen bezichtiging', 'geen proefrit', 'no viewing', 'no test drive']],
  ['Kilométrage douteux ou non garanti', ['compteur trafiqué', 'km non garanti', 'kilométrage non garanti', 'km niet gegarandeerd', 'mileage not guaranteed']],
  ['Contact imposé hors plateforme', ['whatsapp uniquement', 'only whatsapp', 'contact par mail uniquement', 'email only']],
];

/** Visible warning signs. An empty list means "nothing seen", never "safe". */
export function warnings(listing: Listing, market?: MarketView): string[] {
  const text = `${listing.title} ${listing.version} ${listing.description}`.toLowerCase();
  const found = WARNING_WORDS.filter(([, words]) => words.some((word) => text.includes(word))).map(([label]) => label);
  if (market && market.below >= 40) found.unshift('Prix anormalement bas');
  return found;
}
