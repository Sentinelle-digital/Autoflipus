export interface Filters {
  q: string;
  country: '' | 'BE' | 'NL';
  minPrice?: number;
  maxPrice?: number;
  minYear?: number;
  maxMileage?: number;
  fuel: string;
  gearbox: string;
}

export const NO_FILTERS: Filters = { q: '', country: '', fuel: '', gearbox: '' };
export const FUELS = ['Essence', 'Diesel', 'Hybride', 'Électrique', 'GPL'];
export const GEARBOXES = ['Manuelle', 'Automatique'];

export const activeFilters = (f: Filters) =>
  [f.minPrice, f.maxPrice, f.minYear, f.maxMileage, f.fuel, f.gearbox].filter(Boolean).length;

function query(params: Record<string, string | number | undefined>): string {
  const out = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) if (value !== undefined && value !== '') out.set(key, String(value));
  return out.toString();
}

export const serverQuery = (f: Filters) =>
  query({
    q: f.q.trim(), country: f.country, min_price: f.minPrice, max_price: f.maxPrice, min_year: f.minYear,
    max_mileage: f.maxMileage, fuel: f.fuel, gearbox: f.gearbox,
  });

const AS24_FUEL: Record<string, string> = { Essence: 'B', Diesel: 'D', Hybride: '2', Électrique: 'E', GPL: 'L' };
const MOBILE_FUEL: Record<string, string> = {
  Essence: 'PETROL', Diesel: 'DIESEL', Hybride: 'HYBRID', Électrique: 'ELECTRIC', GPL: 'LPG',
};

/** Sites the server may not read: the search opens there, already filled in. */
export function directLinks(f: Filters): { label: string; url: string }[] {
  const autoscout = query({
    sort: 'age', desc: 1, atype: 'C', q: f.q.trim(), pricefrom: f.minPrice, priceto: f.maxPrice,
    fregfrom: f.minYear, kmto: f.maxMileage, fuel: AS24_FUEL[f.fuel],
    gear: f.gearbox === 'Automatique' ? 'A' : f.gearbox === 'Manuelle' ? 'M' : undefined,
  });
  const mobile = query({
    dam: 'false', isSearchRequest: 'true', s: 'Car', q: f.q.trim(),
    p: f.minPrice || f.maxPrice ? `${f.minPrice ?? ''}:${f.maxPrice ?? ''}` : undefined,
    ml: f.maxMileage && `:${f.maxMileage}`, fr: f.minYear && `${f.minYear}:`, fuel: MOBILE_FUEL[f.fuel],
    gear: f.gearbox === 'Automatique' ? 'AUTOMATIC' : f.gearbox === 'Manuelle' ? 'MANUAL' : undefined,
  });
  const belgium = { label: 'AutoScout24 BE', url: `https://www.autoscout24.be/fr/lst?cy=B&${autoscout}` };
  const netherlands = { label: 'AutoScout24 NL', url: `https://www.autoscout24.nl/lst?cy=NL&${autoscout}` };
  return [
    ...(f.country === 'NL' ? [] : [belgium]),
    ...(f.country === 'BE' ? [] : [netherlands]),
    { label: 'mobile.de', url: `https://suchen.mobile.de/fahrzeuge/search.html?${mobile}` },
  ];
}
