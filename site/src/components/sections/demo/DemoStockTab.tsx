import { t } from '../../../lib/i18n';
import { useState, useMemo } from 'react';
import { Download } from 'lucide-react';
import { DEMO_STOCK_ITEMS, type StockItem } from '../../../data/features';
import { downloadCsv, formatEuro } from '../../../lib/format';

type StatusFilter = 'Tous' | StockItem['status'];

const STATUS_OPTIONS: StatusFilter[] = [
  'Tous',
  'À négocier',
  'En préparation',
  'En vente',
  'Vendu',
];

export function DemoStockTab() {
  const [filter, setFilter] = useState<StatusFilter>('Tous');
  const [selectedId, setSelectedId] = useState<string>(DEMO_STOCK_ITEMS[0].id);

  const visible = useMemo(() => {
    if (filter === 'Tous') return DEMO_STOCK_ITEMS;
    return DEMO_STOCK_ITEMS.filter((item) => item.status === filter);
  }, [filter]);

  const totals = useMemo(() => {
    const invested = visible.reduce((sum, i) => sum + i.buyPrice + i.expenses, 0);
    const target = visible.reduce((sum, i) => sum + i.targetPrice, 0);
    return { invested, target, margin: target - invested };
  }, [visible]);

  const activeItem =
    visible.find((i) => i.id === selectedId) ?? visible[0] ?? DEMO_STOCK_ITEMS[0];

  const handleExportCsv = () => {
    const header = [
      t('Référence'),
      t('Véhicule'),
      t('Marché'),
      t('Statut'),
      t('Prix achat (EUR)'),
      t('Dépenses (EUR)'),
      t('Prix cible (EUR)'),
      t('Marge brute (EUR)'),
      t('Note'),
    ];
    const rows = visible.map((i) => [
      i.id,
      i.vehicle,
      i.market,
      t(i.status),
      String(i.buyPrice),
      String(i.expenses),
      String(i.targetPrice),
      String(i.targetPrice - i.buyPrice - i.expenses),
      i.note,
    ]);
    downloadCsv('flipus-stock-exemple.csv', [header, ...rows]);
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 border-b border-white/8 pb-5">
        <div className="flex flex-wrap gap-1.5">
          {STATUS_OPTIONS.map((status) => (
            <button
              key={status}
              type="button"
              onClick={() => setFilter(status)}
              className={`rounded-lg px-3 py-1.5 text-sm font-medium transition-colors whitespace-nowrap ${
                filter === status
                  ? 'bg-white/12 text-white border border-white/30'
                  : 'bg-[#0B0F0D] text-[#9AA59F] border border-white/8 hover:text-[#F4F5F2]'
              }`}
            >
              {t(status)}
            </button>
          ))}
        </div>

        <button
          type="button"
          onClick={handleExportCsv}
          className="inline-flex h-12 items-center justify-center gap-2 rounded-lg border border-white/15 bg-[#141A17] px-4 text-sm font-medium text-[#F4F5F2] hover:border-[#3FE0A3]/60 hover:text-[#3FE0A3] transition-colors whitespace-nowrap shrink-0"
        >
          <Download className="h-3.5 w-3.5" />
          <span>{t('Télécharger la liste')}</span>
        </button>
      </div>

      {/* Résumé portefeuille */}
      <div className="grid grid-cols-1 sm:grid-cols-3 gap-5">
        <div className="rounded-[10px] bg-[#0B0F0D] border border-white/8 p-4">
          <p className="text-sm text-[#8F9A94]">{t('Argent investi')}</p>
          <p className="mt-1 font-mono text-xl font-medium text-[#F4F5F2] tabular-nums">
            {formatEuro(totals.invested)}
          </p>
        </div>
        <div className="rounded-[10px] bg-[#0B0F0D] border border-white/8 p-4">
          <p className="text-sm text-[#8F9A94]">{t('Revente prévue')}</p>
          <p className="mt-1 font-mono text-xl font-medium text-[#F4F5F2] tabular-nums">
            {formatEuro(totals.target)}
          </p>
        </div>
        <div className="rounded-[10px] bg-[#0B0F0D] border border-white/8 p-4">
          <p className="text-sm text-[#8F9A94]">{t('Marge prévue')}</p>
          <p className="mt-1 font-mono text-xl font-medium text-[#3FE0A3] tabular-nums">
            +{formatEuro(totals.margin)}
          </p>
        </div>
      </div>

      {/* Tableau responsive sans écrasement */}
      <div className="overflow-x-auto rounded-[10px] border border-white/8 bg-[#0B0F0D]">
        <table className="w-full min-w-[680px] text-left text-base">
          <thead className="border-b border-white/8 text-sm text-[#7F8A84]">
            <tr>
              <th className="py-3 px-4 font-medium">{t('Réf.')}</th>
              <th className="py-3 px-4 font-medium">{t('Véhicule')}</th>
              <th className="py-3 px-4 font-medium">{t('Pays')}</th>
              <th className="py-3 px-4 font-medium">{t('Statut')}</th>
              <th className="py-3 px-4 font-medium text-right">{t('Achat + frais')}</th>
              <th className="py-3 px-4 font-medium text-right">{t('Revente')}</th>
              <th className="py-3 px-4 font-medium text-right">{t('Marge')}</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-white/6">
            {visible.map((row) => {
              const margin = row.targetPrice - row.buyPrice - row.expenses;
              const isSelected = row.id === activeItem.id;
              return (
                <tr
                  key={row.id}
                  onClick={() => setSelectedId(row.id)}
                  className={`cursor-pointer transition-colors ${
                    isSelected ? 'bg-white/6' : 'hover:bg-white/[0.03]'
                  }`}
                >
                  <td className="py-3.5 px-4 font-mono text-sm text-[#8F9A94] tabular-nums">
                    {row.id}
                  </td>
                  <td className="py-3.5 px-4 font-medium text-[#F4F5F2]">
                    {row.vehicle}
                  </td>
                  <td className="py-3.5 px-4 font-mono text-sm text-[#B2BBB6]">
                    {row.market}
                  </td>
                  <td className="py-3.5 px-4 text-sm text-[#C7D0CB]">
                    {t(row.status)}
                  </td>
                  <td className="py-3.5 px-4 font-mono text-sm text-right text-[#B2BBB6] tabular-nums">
                    {formatEuro(row.buyPrice + row.expenses)}
                  </td>
                  <td className="py-3.5 px-4 font-mono text-sm text-right text-[#F4F5F2] tabular-nums">
                    {formatEuro(row.targetPrice)}
                  </td>
                  <td className="py-3.5 px-4 font-mono text-sm text-right text-[#3FE0A3] tabular-nums">
                    +{formatEuro(margin)}
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>

      {/* Note & documents du dossier sélectionné */}
      <div className="rounded-[10px] border border-white/8 bg-[#0B0F0D] p-5 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
        <div>
          <p className="text-sm text-[#8F9A94]">{t('Note sur la voiture')}</p>
          <p className="mt-1 text-base text-[#E6EAE7]">{activeItem.note}</p>
        </div>
        <span className="text-sm text-[#7F8A84] shrink-0">{t('Dépenses, notes et documents')}</span>
      </div>
    </div>
  );
}
