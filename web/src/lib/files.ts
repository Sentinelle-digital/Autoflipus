import type { Car } from './cars';
import { marginOf } from './cars';
import { t } from './i18n';
import { STATUS_LABELS } from './vehicle';

type Cell = string | number | undefined;

/** Titles and links come from adverts: a spreadsheet must never read one as a formula. */
function cell(value: Cell): string {
  if (typeof value === 'number') return String(Math.round(value));
  const text = value ?? '';
  const safe = /^[\s]*[=+\-@]/.test(text) ? `'${text}` : text;
  return /[";\r\n]/.test(safe) ? `"${safe.replaceAll('"', '""')}"` : safe;
}

const COLUMNS: [string, (car: Car) => Cell][] = [
  ['Marque', ({ vehicle }) => vehicle.brand],
  ['Modèle', ({ vehicle }) => vehicle.model],
  ['Version', ({ vehicle }) => vehicle.version],
  ['Année', ({ vehicle }) => vehicle.year],
  ['Kilomètres', ({ vehicle }) => vehicle.mileageKm],
  ['Carburant', ({ vehicle }) => t(vehicle.fuel)],
  ['Étape', ({ vehicle }) => t(STATUS_LABELS[vehicle.crmStatus])],
  ['Prix demandé', ({ vehicle }) => vehicle.askingPrice],
  ['Prix d’achat', ({ vehicle }) => vehicle.finalPurchasePrice],
  ['Frais', ({ report }) => report.costs],
  ['Coût total', ({ report }) => report.total],
  ['Prix de revente visé', ({ report }) => report.realistic.price],
  ['Vendue à', ({ vehicle }) => vehicle.salePrice],
  ['Marge', marginOf],
  ['Numéro de châssis (VIN)', ({ vehicle }) => vehicle.vin],
  ['Annonce', ({ vehicle }) => vehicle.listingUrl],
];

/** Semicolons and the byte order mark: Excel in Belgium and the Netherlands opens it as a table. */
export const stockCsv = (cars: Car[]) =>
  `\uFEFF${[COLUMNS.map(([label]) => cell(t(label))), ...cars.map((car) => COLUMNS.map(([, read]) => cell(read(car))))].map((row) => row.join(';')).join('\r\n')}\r\n`;

export function saveFile(name: string, content: string, type: string) {
  const url = URL.createObjectURL(new Blob([content], { type }));
  const link = document.createElement('a');
  link.href = url;
  link.download = name;
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 10_000);
}
