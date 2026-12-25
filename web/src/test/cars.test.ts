import { describe, expect, it } from 'vitest';
import { largePhoto } from '../components/ui';
import { tasks, toCars, totals } from '../lib/cars';
import type { Vehicle } from '../lib/vehicle';

const car = (id: string, fields: Partial<Vehicle>): Vehicle => ({
  id, brand: 'Audi', model: 'A3', year: 2019, mileageKm: 90000, fuel: 'Diesel', originCountry: 'BE', sellerType: 'PRIVATE',
  askingPrice: 10000, negotiatedPrice: 9000, resaleRealistic: 11000, crmStatus: 'TO_CONTACT', riskScore: 75, riskLevel: 'LOW', createdAtMs: 1, ...fields,
});

describe('dashboard figures', () => {
  it('never mix money hoped for, spent and earned', () => {
    const cars = toCars([
      car('a', {}),
      car('b', { crmStatus: 'FOR_SALE', finalPurchasePrice: 8000 }),
      car('c', { crmStatus: 'SOLD', finalPurchasePrice: 7000, salePrice: 9000 }),
      car('d', { crmStatus: 'ABANDONED' }),
    ], [{ id: 'e', vehicleId: 'c', category: '', label: 'Pneus', amount: 300 }]);
    expect(totals(cars)).toEqual({
      wanted: 1, owned: 1, sold: 1, budget: 9000, possible: 2000, invested: 8000, expected: 3000, earned: 1700,
    });
  });
});

describe('next steps', () => {
  it('put reminders first, then the most advanced deals, once per car', () => {
    const cars = toCars([
      car('first call', {}),
      car('better call', { resaleRealistic: 14000 }),
      car('deal', { crmStatus: 'NEGOTIATING' }),
      car('note', { reminderText: ' Rappeler lundi ' }),
      car('unpriced', { crmStatus: 'SOLD' }),
      car('sold', { crmStatus: 'SOLD', salePrice: 9000 }),
      car('left', { crmStatus: 'ABANDONED', reminderText: 'Oublier' }),
    ], []);
    expect(tasks(cars).map((task) => task.car.vehicle.id)).toEqual(['note', 'unpriced', 'deal', 'better call', 'first call']);
    expect(tasks(cars)[0]).toMatchObject({ text: 'Rappeler lundi', own: true });
  });
});

it('does not take the notes of the phone app for the person’s reminders', () => {
  const [plain, risky] = tasks(toCars([
    car('plain', { reminderText: 'Vérifier avant contact : Aucun contact vendeur public', resaleRealistic: 15000 }),
    car('risky', { reminderText: 'Vérifier avant contact : Aucun contact vendeur public ; Acompte demandé' }),
  ], []));
  expect(plain).toMatchObject({ text: 'Contacter le vendeur' });
  expect(risky).toMatchObject({ text: 'Contrôler l’annonce avant d’écrire au vendeur' });
  expect(plain.own ?? risky.own).toBeUndefined();
});

it('asks the large photo only from sites that serve several sizes', () => {
  expect(largePhoto('https://images.marktplaats.com/x?rule=ecg_mp_eps$_83.jpg')).toBe('https://images.marktplaats.com/x?rule=ecg_mp_eps$_86.jpg');
  expect(largePhoto('https://example.com/a_83.jpg')).toBe('https://example.com/a_83.jpg');
});
