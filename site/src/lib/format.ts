import { LOCALE } from './i18n';

export function formatEuro(value: number): string {
  return new Intl.NumberFormat(LOCALE, {
    style: 'currency',
    currency: 'EUR',
    maximumFractionDigits: 0,
  }).format(Math.round(value));
}

export function formatNumber(value: number): string {
  return new Intl.NumberFormat(LOCALE).format(Math.round(value));
}

export function downloadCsv(filename: string, rows: string[][]): void {
  const escapeCell = (cell: string) => {
    const normalized = cell.replace(/"/g, '""');
    return /[",;\n]/.test(normalized) ? `"${normalized}"` : normalized;
  };
  const csvContent =
    '\uFEFF' + rows.map((row) => row.map(escapeCell).join(';')).join('\n');
  const blob = new Blob([csvContent], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  link.style.display = 'none';
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}
