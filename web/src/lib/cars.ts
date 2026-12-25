import { report, type Report } from './profit';
import { vehicleTitle, type CrmStatus, type Expense, type Vehicle } from './vehicle';

export interface Car {
  vehicle: Vehicle;
  own: Expense[];
  report: Report;
}

export const GROUPS = {
  'À acheter': ['TO_CONTACT', 'VISIT_PLANNED', 'NEGOTIATING'],
  'En stock': ['PURCHASED', 'IN_PREP', 'FOR_SALE'],
  'Archivé': ['SOLD', 'ABANDONED'],
} as const satisfies Record<string, CrmStatus[]>;
export type Group = keyof typeof GROUPS;

export const groupOf = (status: CrmStatus) =>
  (Object.keys(GROUPS) as Group[]).find((name) => (GROUPS[name] as readonly CrmStatus[]).includes(status))!;

export const toCars = (vehicles: Vehicle[], expenses: Expense[]): Car[] =>
  vehicles.map((vehicle) => {
    const own = expenses.filter((expense) => expense.vehicleId === vehicle.id);
    return { vehicle, own, report: report(vehicle, own) };
  });

export const marginOf = ({ report: figures }: Car) => figures.sold ?? figures.realistic.margin;
export const byMargin = (a: Car, b: Car) => marginOf(b) - marginOf(a);

/** The offer aimed at is not a dream: far below the asking price, the margin shown would mislead. */
export const reachable = ({ vehicle, report: figures }: Car) => figures.purchase >= vehicle.askingPrice * 0.8;

const plain = (text: string) => text.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();
/** Every typed word must be somewhere in the car's sheet. */
export function matching(cars: Car[], typed: string): Car[] {
  const words = plain(typed).split(/\s+/).filter(Boolean);
  return cars.filter(({ vehicle: v }) => {
    const sheet = plain([vehicleTitle(v), v.year, v.fuel, v.location, v.vin, v.sellerName, v.sourcePlatform].join(' '));
    return words.every((word) => sheet.includes(word));
  });
}

export const STOCK_ORDERS: [string, (a: Car, b: Car) => number][] = [
  ['Ajout récent', (a, b) => b.vehicle.createdAtMs - a.vehicle.createdAtMs],
  ['Meilleure marge', byMargin],
  ['Meilleur rendement', (a, b) => b.report.roiPercent - a.report.roiPercent],
  ['Coût le plus bas', (a, b) => a.report.total - b.report.total],
];

const sum = (cars: Car[], value: (car: Car) => number) => cars.reduce((total, car) => total + value(car), 0);

export function totals(cars: Car[]) {
  const wanted = cars.filter((car) => groupOf(car.vehicle.crmStatus) === 'À acheter');
  const owned = cars.filter((car) => groupOf(car.vehicle.crmStatus) === 'En stock');
  const sold = cars.filter((car) => car.report.sold !== undefined);
  return {
    wanted: wanted.length,
    owned: owned.length,
    sold: sold.length,
    budget: sum(wanted, (car) => car.report.total),
    possible: sum(wanted, marginOf),
    invested: sum(owned, (car) => car.report.total),
    expected: sum(owned, marginOf),
    earned: sum(sold, marginOf),
  };
}

export interface Task {
  car: Car;
  text: string;
  /** Written by the person, so never translated. */
  own?: boolean;
}

// Money already spent or a deal in progress comes before a first call.
const STEPS: [CrmStatus, string][] = [
  ['NEGOTIATING', 'Conclure le prix avec le vendeur'],
  ['VISIT_PLANNED', 'Préparer la visite et les papiers à demander'],
  ['PURCHASED', 'Lancer la préparation'],
  ['IN_PREP', 'Noter les frais, puis mettre en vente'],
  ['FOR_SALE', 'Suivre la vente, noter le prix obtenu'],
  ['TO_CONTACT', 'Contacter le vendeur'],
];

// Notes the phone app writes itself in the reminder field (LiveListingStockBuilder).
const CHECK_FIRST = 'Vérifier avant contact : ';
const PHONE_NOTES = [CHECK_FIRST, 'Prix déjà baissé de ', "Voir plus d'annonces similaires"];
const phoneNote = (note = '') => PHONE_NOTES.some((start) => note.startsWith(start));
/** Many honest adverts hide the phone number: alone, that is no reason to be careful. */
const suspicious = (note = '') =>
  note.startsWith(CHECK_FIRST) && note.slice(CHECK_FIRST.length).split(' ; ').some((sign) => sign !== 'Aucun contact vendeur public');

/** One next step per car: the person's own reminders first, then the most advanced deals. */
export function tasks(cars: Car[]): Task[] {
  const open = cars.filter((car) => groupOf(car.vehicle.crmStatus) !== 'Archivé');
  const reminders = open.filter(({ vehicle: { reminderText } }) => reminderText?.trim() && !phoneNote(reminderText));
  const unpriced = cars.filter((car) => car.vehicle.crmStatus === 'SOLD' && !car.vehicle.salePrice);
  return [
    ...reminders.map((car) => ({ car, text: car.vehicle.reminderText!.trim(), own: true })),
    ...unpriced.map((car) => ({ car, text: 'Noter le prix de vente' })),
    ...STEPS.flatMap(([status, text]) =>
      open.filter((car) => car.vehicle.crmStatus === status && !reminders.includes(car)).sort(byMargin).map((car) => ({
        car, text: status === 'TO_CONTACT' && suspicious(car.vehicle.reminderText) ? 'Contrôler l’annonce avant d’écrire au vendeur' : text,
      })),
    ),
  ];
}
