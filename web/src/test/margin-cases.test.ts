import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { expect, it } from 'vitest';
import { importCosts, suggestDeal } from '../lib/profit';

interface MarginCase {
  from: string; to: string; year: number; mileageKm: number; price: number; marginPercent: number;
  expected: { offer: number; fees: number; resale: number; ceiling: number; import: number; tax: string | null };
}

// The phone app checks the same file (MarginCasesTest.kt): both must give the same figures.
const { currentYear, cases } = JSON.parse(
  readFileSync(join(import.meta.dirname, '../../../app/src/test/resources/margin-cases.json'), 'utf8'),
) as { currentYear: number; cases: MarginCase[] };

it.each(cases)('$from to $to, $year, $mileageKm km, $price €', (one) => {
  const { transport, inspection, vat, tax = null } = importCosts(one.from, one.to, one, currentYear);
  expect({ ...suggestDeal(one.price, one.marginPercent, one.from), import: transport + inspection + vat, tax }).toEqual(one.expected);
});
