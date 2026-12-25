import { report, type Report } from './profit';
import type { CrmStatus, Expense, Vehicle } from './vehicle';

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

/** One next step per car: the person's own reminders first, then the most advanced deals. */
export function tasks(cars: Car[]): Task[] {
  const open = cars.filter((car) => groupOf(car.vehicle.crmStatus) !== 'Archivé');
  const reminders = open.filter((car) => car.vehicle.reminderText?.trim());
  const unpriced = cars.filter((car) => car.vehicle.crmStatus === 'SOLD' && !car.vehicle.salePrice);
  return [
    ...reminders.map((car) => ({ car, text: car.vehicle.reminderText!.trim(), own: true })),
    ...unpriced.map((car) => ({ car, text: 'Noter le prix de vente' })),
    ...STEPS.flatMap(([status, text]) =>
      open.filter((car) => car.vehicle.crmStatus === status && !reminders.includes(car)).sort(byMargin).map((car) => ({ car, text })),
    ),
  ];
}
