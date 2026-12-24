import { useState, useMemo } from 'react';
import { ArrowRight, Search } from 'lucide-react';
import {
  DEMO_LISTINGS,
  type DemoListing,
  type VehicleCategory,
} from '../../../data/features';
import type { MarketCode } from '../../../data/markets';
import { formatEuro, formatNumber } from '../../../lib/format';
import { SafeImage } from '../../ui/SafeImage';

interface DemoSourcingTabProps {
  selectedListingId: string;
  onSelectListing: (listing: DemoListing, goToProfitability?: boolean) => void;
}

const MARKET_OPTIONS: ('ALL' | MarketCode)[] = ['ALL', 'DE', 'NL', 'LU', 'BE', 'FR', 'ES'];
const CATEGORY_OPTIONS: ('ALL' | VehicleCategory)[] = [
  'ALL',
  'SUV',
  'Compacte sportive',
  'Break premium',
];

export function DemoSourcingTab({
  selectedListingId,
  onSelectListing,
}: DemoSourcingTabProps) {
  const [country, setCountry] = useState<'ALL' | MarketCode>('ALL');
  const [category, setCategory] = useState<'ALL' | VehicleCategory>('ALL');
  const [maxPrice, setMaxPrice] = useState<number>(110000);
  const [query, setQuery] = useState('');

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return DEMO_LISTINGS.filter((item) => {
      if (country !== 'ALL' && item.market !== country) return false;
      if (category !== 'ALL' && item.category !== category) return false;
      if (item.askPrice > maxPrice) return false;
      if (
        q &&
        !`${item.title} ${item.brand} ${item.model} ${item.city}`
          .toLowerCase()
          .includes(q)
      ) {
        return false;
      }
      return true;
    });
  }, [country, category, maxPrice, query]);

  return (
    <div className="space-y-6">
      {/* Barre de filtres fidèle au parcours de sourcing multi-marchés */}
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4 border-b border-white/8 pb-6">
        <div>
          <label
            htmlFor="af-src-query"
            className="block text-xs text-[#8F9A94] mb-1.5"
          >
            Marque ou modèle
          </label>
          <div className="relative">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[#7F8A84]" />
            <input
              id="af-src-query"
              type="text"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Audi, Golf R..."
              className="w-full h-10 rounded-lg bg-[#070908] border border-white/12 pl-9 pr-3 text-sm text-[#F4F5F2] placeholder:text-[#7F8A84] focus:border-[#3FE0A3] focus:outline-none"
            />
          </div>
        </div>

        <div>
          <label
            htmlFor="af-src-country"
            className="block text-xs text-[#8F9A94] mb-1.5"
          >
            Pays
          </label>
          <select
            id="af-src-country"
            value={country}
            onChange={(e) => setCountry(e.target.value as 'ALL' | MarketCode)}
            className="w-full h-10 rounded-lg bg-[#070908] border border-white/12 px-3 text-sm text-[#F4F5F2] focus:border-[#3FE0A3] focus:outline-none"
          >
            {MARKET_OPTIONS.map((code) => (
              <option key={code} value={code}>
                {code === 'ALL' ? 'Tous les marchés (6)' : code}
              </option>
            ))}
          </select>
        </div>

        <div>
          <label
            htmlFor="af-src-category"
            className="block text-xs text-[#8F9A94] mb-1.5"
          >
            Catégorie
          </label>
          <select
            id="af-src-category"
            value={category}
            onChange={(e) =>
              setCategory(e.target.value as 'ALL' | VehicleCategory)
            }
            className="w-full h-10 rounded-lg bg-[#070908] border border-white/12 px-3 text-sm text-[#F4F5F2] focus:border-[#3FE0A3] focus:outline-none"
          >
            {CATEGORY_OPTIONS.map((cat) => (
              <option key={cat} value={cat}>
                {cat === 'ALL' ? 'Toutes catégories' : cat}
              </option>
            ))}
          </select>
        </div>

        <div>
          <div className="flex items-center justify-between text-xs mb-2">
            <label htmlFor="af-src-price" className="text-[#8F9A94]">
              Prix maximum
            </label>
            <span className="font-mono text-[#F4F5F2] tabular-nums">
              {formatEuro(maxPrice)}
            </span>
          </div>
          <div className="flex h-10 items-center">
            <input
              id="af-src-price"
              type="range"
              min={25000}
              max={110000}
              step={1000}
              value={maxPrice}
              onChange={(e) => setMaxPrice(Number(e.target.value))}
              className="af-range"
            />
          </div>
        </div>
      </div>

      {/* Résultats de démonstration */}
      <div className="flex items-center justify-between text-xs text-[#8F9A94]">
        <span>
          {filtered.length} résultat{filtered.length > 1 ? 's' : ''} exemple
          {filtered.length > 1 ? 's' : ''} affiché{filtered.length > 1 ? 's' : ''}
        </span>
        <span>Disponibilité réelle dépendante des sources accessibles</span>
      </div>

      {filtered.length === 0 ? (
        <div className="rounded-xl border border-white/8 bg-[#070908] p-10 text-center">
          <p className="text-sm text-[#B2BBB6]">
            Aucun véhicule fictif ne correspond à ces filtres.
          </p>
          <button
            type="button"
            onClick={() => {
              setCountry('ALL');
              setCategory('ALL');
              setMaxPrice(110000);
              setQuery('');
            }}
            className="mt-4 inline-flex h-9 items-center justify-center rounded-lg border border-white/14 px-4 text-xs font-medium text-[#F4F5F2] hover:border-[#3FE0A3] hover:text-[#3FE0A3] transition-colors"
          >
            Réinitialiser les filtres
          </button>
        </div>
      ) : (
        <div className="grid gap-5 md:grid-cols-3">
          {filtered.map((item) => {
            const marginEst =
              item.estimatedResale -
              item.askPrice -
              item.estimatedImportFees -
              item.estimatedPrepFees;
            const isSelected = item.id === selectedListingId;
            return (
              <article
                key={item.id}
                className={`rounded-xl border overflow-hidden flex flex-col bg-[#0B0F0D] transition-colors ${
                  isSelected
                    ? 'border-[#3FE0A3]/60'
                    : 'border-white/10 hover:border-white/25'
                }`}
              >
                <div className="relative aspect-[4/3] w-full overflow-hidden bg-[#111613]">
                  <SafeImage
                    src={item.image}
                    alt={item.imageAlt}
                    fallbackTitle={item.title}
                    className="h-full w-full object-cover"
                  />
                </div>

                <div className="p-5 flex-1 flex flex-col justify-between">
                  <div>
                    <p className="font-mono text-[11px] text-[#8F9A94] tabular-nums">
                      {item.market} · {item.city} · {item.year} ·{' '}
                      {formatNumber(item.mileageKm)} km
                    </p>
                    <h4 className="mt-1.5 text-base font-semibold text-[#F4F5F2]">
                      {item.title}
                    </h4>
                    <p className="mt-1 text-xs text-[#9AA59F]">
                      {item.fuel} · {item.transmission} · {item.powerHp} ch
                    </p>
                  </div>

                  <div className="mt-5 pt-4 border-t border-white/8">
                    <div className="flex items-baseline justify-between gap-2">
                      <div>
                        <p className="text-[11px] text-[#7F8A84]">Affiché</p>
                        <p className="font-mono text-base font-medium text-[#F4F5F2] tabular-nums">
                          {formatEuro(item.askPrice)}
                        </p>
                      </div>
                      <div className="text-right">
                        <p className="text-[11px] text-[#7F8A84]">Marge est.</p>
                        <p className="font-mono text-base font-medium text-[#3FE0A3] tabular-nums">
                          +{formatEuro(marginEst)}
                        </p>
                      </div>
                    </div>

                    <button
                      type="button"
                      onClick={() => onSelectListing(item, true)}
                      className="mt-4 flex h-10 w-full items-center justify-center gap-2 rounded-lg border border-white/14 bg-[#141A17] text-xs font-medium text-[#F4F5F2] hover:border-[#3FE0A3]/60 hover:text-[#3FE0A3] transition-colors whitespace-nowrap"
                    >
                      <span>Analyser la rentabilité</span>
                      <ArrowRight className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>
              </article>
            );
          })}
        </div>
      )}
    </div>
  );
}
