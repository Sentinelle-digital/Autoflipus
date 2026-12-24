import { useState, useEffect } from 'react';
import type { DemoListing } from '../../../data/features';
import { formatEuro } from '../../../lib/format';
import { SafeImage } from '../../ui/SafeImage';

interface DemoProfitabilityTabProps {
  listing: DemoListing;
}

type ScenarioKey = 'prudent' | 'realiste' | 'ambitieux';

const SCENARIO_META: Record<
  ScenarioKey,
  { label: string; factor: number; note: string }
> = {
  prudent: {
    label: 'Prudent',
    factor: 0.96,
    note: 'Revente rapide avec décote de sécurité de 4 %.',
  },
  realiste: {
    label: 'Réaliste',
    factor: 1.0,
    note: 'Cote cible médiane estimée dans cet exemple.',
  },
  ambitieux: {
    label: 'Ambitieux',
    factor: 1.035,
    note: 'Présentation optimale et délai de vente plus long.',
  },
};

export function DemoProfitabilityTab({ listing }: DemoProfitabilityTabProps) {
  const [scenario, setScenario] = useState<ScenarioKey>('realiste');
  const [buyPrice, setBuyPrice] = useState(listing.askPrice);
  const [importFees, setImportFees] = useState(listing.estimatedImportFees);
  const [prepFees, setPrepFees] = useState(listing.estimatedPrepFees);

  useEffect(() => {
    setBuyPrice(listing.askPrice);
    setImportFees(listing.estimatedImportFees);
    setPrepFees(listing.estimatedPrepFees);
  }, [listing]);

  const targetResale = Math.round(
    (listing.estimatedResale * SCENARIO_META[scenario].factor) / 50
  ) * 50;
  const totalCost = buyPrice + importFees + prepFees;
  const netMargin = targetResale - totalCost;
  const marginPct = totalCost > 0 ? (netMargin / totalCost) * 100 : 0;
  // Plafond d'achat visant une marge nette cible minimale de 3 000 €
  const targetMinMargin = Math.max(2500, Math.round(targetResale * 0.06));
  const maxBuyCeiling = Math.max(0, targetResale - importFees - prepFees - targetMinMargin);

  const denominator = Math.max(targetResale, totalCost, 1);
  const buyPct = Math.min(100, (buyPrice / denominator) * 100);
  const feesPct = Math.min(100 - buyPct, ((importFees + prepFees) / denominator) * 100);
  const marginBarPct = netMargin > 0 ? Math.max(0, 100 - buyPct - feesPct) : 0;

  return (
    <div className="grid gap-8 lg:grid-cols-12">
      {/* Colonne gauche : Annonce & paramètres ajustables */}
      <div className="lg:col-span-5 space-y-6">
        <div className="flex items-center gap-4 pb-5 border-b border-white/8">
          <div className="h-16 w-24 shrink-0 overflow-hidden rounded-lg bg-[#111613]">
            <SafeImage
              src={listing.image}
              alt={listing.imageAlt}
              fallbackTitle={listing.title}
              className="h-full w-full object-cover"
            />
          </div>
          <div className="min-w-0">
            <p className="font-mono text-[11px] text-[#3FE0A3]">
              {listing.market} · Annonce exemple
            </p>
            <h4 className="text-sm sm:text-base font-semibold text-[#F4F5F2] truncate">
              {listing.title}
            </h4>
            <p className="text-xs text-[#8F9A94]">{listing.year} · {listing.city}</p>
          </div>
        </div>

        <div className="space-y-5">
          <div>
            <div className="flex items-center justify-between text-xs mb-2">
              <label htmlFor="af-prof-buy" className="text-[#B2BBB6]">
                Prix d’achat négocié
              </label>
              <span className="font-mono text-sm text-[#F4F5F2] tabular-nums">
                {formatEuro(buyPrice)}
              </span>
            </div>
            <input
              id="af-prof-buy"
              type="range"
              min={Math.round(listing.askPrice * 0.8)}
              max={Math.round(listing.askPrice * 1.08)}
              step={100}
              value={buyPrice}
              onChange={(e) => setBuyPrice(Number(e.target.value))}
              className="af-range"
            />
          </div>

          <div>
            <div className="flex items-center justify-between text-xs mb-2">
              <label htmlFor="af-prof-import" className="text-[#B2BBB6]">
                Frais d’importation & transport
              </label>
              <span className="font-mono text-sm text-[#F4F5F2] tabular-nums">
                {formatEuro(importFees)}
              </span>
            </div>
            <input
              id="af-prof-import"
              type="range"
              min={300}
              max={4500}
              step={50}
              value={importFees}
              onChange={(e) => setImportFees(Number(e.target.value))}
              className="af-range"
            />
          </div>

          <div>
            <div className="flex items-center justify-between text-xs mb-2">
              <label htmlFor="af-prof-prep" className="text-[#B2BBB6]">
                Préparation & remise en état
              </label>
              <span className="font-mono text-sm text-[#F4F5F2] tabular-nums">
                {formatEuro(prepFees)}
              </span>
            </div>
            <input
              id="af-prof-prep"
              type="range"
              min={200}
              max={5000}
              step={50}
              value={prepFees}
              onChange={(e) => setPrepFees(Number(e.target.value))}
              className="af-range"
            />
          </div>
        </div>

        <p className="text-[11px] leading-relaxed text-[#7F8A84]">
          Simulation illustrative locale : les montants affichés sont fictifs et
          ne remplacent pas un chiffrage comptable ou fiscal réel.
        </p>
      </div>

      {/* Colonne droite : Scénarios, marge nette & décomposition visuelle */}
      <div className="lg:col-span-7 flex flex-col justify-between lg:pl-8 lg:hairline-l">
        <div>
          <div className="flex flex-wrap items-center justify-between gap-4">
            <span className="text-xs font-medium text-[#8F9A94]">
              Scénario de revente
            </span>
            <div
              className="inline-flex items-center gap-1 rounded-lg bg-[#070908] border border-white/10 p-1"
              role="group"
              aria-label="Choisir un scénario de revente"
            >
              {(Object.keys(SCENARIO_META) as ScenarioKey[]).map((key) => (
                <button
                  key={key}
                  type="button"
                  onClick={() => setScenario(key)}
                  className={`rounded-md px-3.5 py-1.5 text-xs font-medium transition-colors whitespace-nowrap ${
                    scenario === key
                      ? 'bg-[#0F241C] text-[#3FE0A3]'
                      : 'text-[#8F9A94] hover:text-[#F4F5F2]'
                  }`}
                >
                  {SCENARIO_META[key].label}
                </button>
              ))}
            </div>
          </div>

          <p className="mt-2 text-xs text-[#7F8A84] text-left sm:text-right">
            {SCENARIO_META[scenario].note}
          </p>

          {/* Résultats majeurs */}
          <div className="mt-6 grid grid-cols-2 sm:grid-cols-3 gap-6 border-y border-white/8 py-6">
            <div>
              <p className="text-xs text-[#8F9A94]">Marge nette estimée</p>
              <p
                className={`mt-1 font-mono text-2xl sm:text-3xl font-semibold tabular-nums ${
                  netMargin >= 0 ? 'text-[#3FE0A3]' : 'text-amber-300'
                }`}
              >
                {netMargin >= 0 ? '+' : ''}
                {formatEuro(netMargin)}
              </p>
              <p className="mt-1 font-mono text-xs text-[#9AA59F] tabular-nums">
                {marginPct.toFixed(1)} % du coût total
              </p>
            </div>

            <div>
              <p className="text-xs text-[#8F9A94]">Prix cible revente</p>
              <p className="mt-1 font-mono text-2xl sm:text-3xl font-medium text-[#F4F5F2] tabular-nums">
                {formatEuro(targetResale)}
              </p>
              <p className="mt-1 text-xs text-[#7F8A84]">
                Coût complet : {formatEuro(totalCost)}
              </p>
            </div>

            <div className="col-span-2 sm:col-span-1">
              <p className="text-xs text-[#8F9A94]">Plafond d’achat</p>
              <p className="mt-1 font-mono text-2xl sm:text-3xl font-medium text-[#F4F5F2] tabular-nums">
                {formatEuro(maxBuyCeiling)}
              </p>
              <p className="mt-1 text-xs text-[#7F8A84]">
                Pour préserver {formatEuro(targetMinMargin)} de marge
              </p>
            </div>
          </div>

          {/* Barre de décomposition visuelle */}
          <div className="mt-6">
            <div className="flex items-center justify-between text-xs text-[#8F9A94] mb-2">
              <span>Décomposition du prix cible</span>
              <span className="font-mono tabular-nums">{formatEuro(targetResale)}</span>
            </div>
            <div className="flex h-3 w-full overflow-hidden rounded-full bg-[#070908]">
              <div
                style={{ width: `${buyPct}%` }}
                className="bg-[#4D5A54] transition-all duration-200"
                title="Prix d’achat"
              />
              <div
                style={{ width: `${feesPct}%` }}
                className="bg-[#88968F] transition-all duration-200"
                title="Frais importation et préparation"
              />
              <div
                style={{ width: `${marginBarPct}%` }}
                className="bg-[#3FE0A3] transition-all duration-200"
                title="Marge nette"
              />
            </div>

            <div className="mt-4 grid grid-cols-3 gap-4 text-xs">
              <div>
                <span className="inline-block h-2 w-2 rounded-xs bg-[#4D5A54] mr-2" />
                <span className="text-[#A3AEA8]">Achat</span>
                <p className="mt-0.5 font-mono text-[#F4F5F2] tabular-nums">
                  {formatEuro(buyPrice)}
                </p>
              </div>
              <div>
                <span className="inline-block h-2 w-2 rounded-xs bg-[#88968F] mr-2" />
                <span className="text-[#A3AEA8]">Import & prépa</span>
                <p className="mt-0.5 font-mono text-[#F4F5F2] tabular-nums">
                  {formatEuro(importFees + prepFees)}
                </p>
              </div>
              <div>
                <span className="inline-block h-2 w-2 rounded-xs bg-[#3FE0A3] mr-2" />
                <span className="text-[#A3AEA8]">Marge nette</span>
                <p className="mt-0.5 font-mono text-[#3FE0A3] tabular-nums">
                  {netMargin >= 0 ? '+' : ''}
                  {formatEuro(netMargin)}
                </p>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
