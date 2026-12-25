import { describe, expect, it } from 'vitest';
import { parseAmount, safeUrl } from '../lib/format';
import { distanceKm, marketView, warnings, type Listing } from '../lib/market';
import { normalizePlate, readPlate } from '../lib/plate';
import { firstOffer, importCost, report, retailPrice, suggestDeal } from '../lib/profit';
import { NO_FILTERS, directLinks, serverQuery, type Filters } from '../lib/search';
import { cleanFields, firstRisk, type Vehicle } from '../lib/vehicle';

let next = 0;
const listing = (change: Partial<Listing> = {}): Listing => {
  next += 1;
  return {
    id: `2ememain:${next}`, source: '2ememain', sourceLabel: '2ememain', url: `https://example.com/${next}`,
    title: 'Volkswagen Golf', brand: 'Volkswagen', model: 'Golf', version: '', brandKey: 'volkswagen', modelKey: 'golf',
    year: 2018, mileageKm: 100_000 + next, price: 12_000, fuel: 'Diesel', gearbox: 'Manuelle', powerHp: 115, country: 'BE',
    location: '', lat: null, lon: null, sellerType: 'PRIVATE', imageUrl: '', description: '', ...change,
  };
};
const vehicle = (change: Partial<Vehicle> = {}): Vehicle => ({
  id: 'a', brand: 'BMW', model: '118d', year: 2018, mileageKm: 1, fuel: 'Diesel', originCountry: 'BE', sellerType: 'PRIVATE',
  askingPrice: 10_000, negotiatedPrice: 9_300, crmStatus: 'TO_CONTACT', riskScore: 75, riskLevel: 'MODERATE', createdAtMs: 0, ...change,
});

describe('profit', () => {
  it('rounds to a dealer price like the phone app', () => {
    expect([0, 1240, 9_760, 10_250].map(retailPrice)).toEqual([0, 1190, 9900, 10_490]);
  });
  it('never offers more than the asking price', () => {
    expect([200, 4_000, 10_000, 20_000].map(firstOffer)).toEqual([200, 3700, 9300, 18_800]);
  });
  it('keeps the ceiling below the asking price', () => {
    const deal = suggestDeal(10_000);
    expect(deal.fees).toBe(500);
    expect(deal.resale).toBeGreaterThan(deal.offer + deal.fees);
    expect(deal.ceiling).toBeLessThanOrEqual(10_000);
  });
  it('counts planned costs and expenses', () => {
    const figures = report(
      vehicle({ finalPurchasePrice: 9_000, repairCost: 300, resaleRealistic: 11_000, sellingFees: 100 }),
      [{ id: 'e', vehicleId: 'a', category: 'AUTRE', label: 'Pneus', amount: 200 }],
    );
    expect(figures.total).toBe(9_500);
    expect(figures.realistic.margin).toBe(1_400);
    expect(figures.sold).toBeUndefined();
  });
  it('uses the real sale price once sold', () => {
    expect(report(vehicle({ finalPurchasePrice: 9_000, salePrice: 10_500, crmStatus: 'SOLD' })).sold).toBe(1_500);
  });
  it('counts the import only across a border', () => {
    expect([importCost('BE', 'BE'), importCost('NL', 'BE'), importCost('BE', 'DE'), importCost('DE', 'BE'), importCost('IT', 'BE')]).toEqual([0, 380, 470, 490, 930]);
  });
});

describe('market price', () => {
  it('needs three similar adverts', () => {
    const target = listing({ price: 10_000 });
    const peers = [listing(), listing({ price: 13_000 }), listing({ price: 12_500 })];
    expect(marketView(target, [target, ...peers.slice(0, 2)], 'BE')).toBeUndefined();
    const view = marketView(target, [target, ...peers], 'BE')!;
    expect(view.median).toBe(12_500);
    expect(view.below).toBeCloseTo(20);
    expect(view.margin).toBe(12_500 - 9_300 - 500);
  });
  it('leaves out other models, fuels, years, countries and copies of one car', () => {
    const target = listing();
    const copy = { mileageKm: 90_000, price: 11_000 };
    const pool = [
      listing({ modelKey: 'polo' }), listing({ fuel: 'Essence' }), listing({ year: 2012 }), listing({ country: 'NL' }),
      listing({ price: null }), listing(copy), listing(copy), listing(copy),
    ];
    expect(marketView(target, pool, 'BE')).toBeUndefined();
  });
  it('measures the distance', () => {
    expect(distanceKm({ lat: 50.85, lon: 4.35 }, { lat: 50.63, lon: 5.57 })).toBeCloseTo(89, 0);
    expect(distanceKm({ lat: 50.85, lon: 4.35 }, { lat: null, lon: null })).toBeUndefined();
  });
  it('shows the warning signs of an advert', () => {
    expect(warnings(listing({ description: 'Acompte par Western Union' }))).toEqual(['Acompte ou paiement demandé avant visite']);
    expect(warnings(listing())).toEqual([]);
  });
});

describe('Dutch plate', () => {
  it('accepts the usual spellings', () => {
    expect(normalizePlate('g-650-kn')).toBe('G650KN');
    expect(['1-ABC-234', '123456', 'ABCDEF', ''].map(normalizePlate)).toEqual([undefined, undefined, undefined, undefined]);
  });
  it('puts the worst news first', () => {
    const report = readPlate(
      'G650KN',
      {
        merk: 'VOLKSWAGEN', handelsbenaming: 'VOLKSWAGEN GOLF', datum_eerste_toelating: '20160310',
        datum_eerste_tenaamstelling_in_nederland: '20190501', tellerstandoordeel: 'Onlogisch', vervaldatum_apk: '20270101',
        openstaande_terugroepactie_indicator: 'Ja',
      },
      ['Benzine', 'Benzine'],
      '20261225',
    );
    expect(report.title).toBe('VOLKSWAGEN GOLF');
    expect(report.details).toBe('1re mise en circulation 10/03/2016 • Essence');
    expect(report.findings.map((finding) => finding.level)).toEqual(['danger', 'warning', 'info', 'good']);
  });
});

describe('stored fields', () => {
  it('fit the Firestore rules', () => {
    expect(cleanFields({ brand: ' ', year: 1900, mileageKm: 12.4, version: '', originCountry: 'IT', askingPrice: -5, sellerName: 'x'.repeat(200) })).toEqual({
      brand: 'Inconnu', year: 1950, mileageKm: 12, version: undefined, originCountry: 'OTHER', askingPrice: 0, sellerName: 'x'.repeat(120),
    });
  });
  it('get the same first verdict as on the phone', () => {
    expect(firstRisk({ originCountry: 'NL' }, 'Golf')).toMatchObject({ score: 75, level: 'MODERATE', flags: ['vin_invalid'] });
    expect(firstRisk({ originCountry: 'NL', vin: 'WVWZZZ1KZAW123456' }, 'acompte')).toMatchObject({ score: 60, level: 'HIGH', recommendation: 'HOLD' });
  });
});

describe('search', () => {
  it('sends only what is filled in', () => {
    expect(serverQuery({ ...NO_FILTERS, q: ' golf ', maxPrice: 9000 })).toBe('q=golf&max_price=9000');
    expect(serverQuery({ ...NO_FILTERS, q: 'golf', country: 'DE' }, 'BE')).toBe('q=golf&country=DE&market=BE');
  });
  it('opens the sites of the chosen country', () => {
    const labels = (country: Filters['country']) => directLinks({ ...NO_FILTERS, q: 'golf', country }).map((link) => link.label);
    expect(labels('BE')).toEqual(['AutoScout24 BE', 'mobile.de']);
    expect(labels('')).toHaveLength(3);
    expect(labels('DE')).toEqual(['AutoScout24 DE', 'mobile.de']);
    expect(labels('PT')).toEqual(['mobile.de']);
  });
  it('reads amounts and refuses strange links', () => {
    expect([parseAmount('12 500 €'), parseAmount('abc')]).toEqual([12_500, undefined]);
    expect(safeUrl('javascript:alert(1)')).toBeUndefined();
    expect(safeUrl('https://example.com/a')).toBe('https://example.com/a');
  });
});
