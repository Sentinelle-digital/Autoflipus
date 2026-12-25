import { describe, expect, it } from 'vitest';
import { toCars } from '../lib/cars';
import { stockCsv } from '../lib/files';
import type { Vehicle } from '../lib/vehicle';

const car = (fields: Partial<Vehicle>): Vehicle => ({
  id: 'a', brand: 'Audi', model: 'A3', year: 2019, mileageKm: 80000, fuel: 'Diesel', originCountry: 'BE', sellerType: 'DEALER',
  askingPrice: 12000, negotiatedPrice: 11000, resaleRealistic: 13990, crmStatus: 'TO_CONTACT', riskScore: 75, riskLevel: 'LOW', createdAtMs: 1, ...fields,
});

describe('stock file', () => {
  it('has one line per car with its figures', () => {
    const [head, line, end] = stockCsv(toCars([car({ repairCost: 500 })], [])).split('\r\n');
    expect(head.startsWith('\uFEFFMarque;Modèle;')).toBe(true);
    expect(line).toBe('Audi;A3;;2019;80000;Diesel;À contacter;12000;;500;11500;13990;;2490;;');
    expect(head.split(';')).toHaveLength(line.split(';').length);
    expect(end).toBe('');
  });

  it('keeps separators inside a cell and never holds a formula', () => {
    const line = stockCsv(toCars([car({ version: 'S line; "Black"', model: '=HYPERLINK("x")' })], [])).split('\r\n')[1];
    expect(line).toContain('"S line; ""Black"""');
    expect(line).toContain(`"'=HYPERLINK(""x"")"`);
  });
});
