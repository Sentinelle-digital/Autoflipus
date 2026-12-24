import { useState } from 'react';
import { EUROPEAN_MARKETS, type MarketCode } from '../../../data/markets';

export function DemoImportTab() {
  const [marketCode, setMarketCode] = useState<MarketCode>('DE');
  const market =
    EUROPEAN_MARKETS.find((m) => m.code === marketCode) ?? EUROPEAN_MARKETS[4];

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap gap-2">
        {EUROPEAN_MARKETS.map((m) => (
          <button
            key={m.code}
            type="button"
            onClick={() => setMarketCode(m.code)}
            className={`h-9 rounded-lg border px-3.5 text-sm font-medium transition-colors whitespace-nowrap ${
              m.code === marketCode
                ? 'border-[#3FE0A3]/60 bg-[#0F241C] text-[#3FE0A3]'
                : 'border-white/10 bg-[#0B0F0D] text-[#A3AEA8] hover:text-[#F4F5F2]'
            }`}
          >
            {m.name}
          </button>
        ))}
      </div>

      <div className="grid gap-6 lg:grid-cols-3">
        <div className="rounded-xl border border-white/10 bg-[#0B0F0D] p-6">
          <h4 className="text-base font-semibold text-[#F4F5F2]">
            Les papiers
          </h4>
          <p className="mt-3 text-base leading-relaxed text-[#B2BBB6]">
            {market.importNote}
          </p>
        </div>

        <div className="rounded-xl border border-white/10 bg-[#0B0F0D] p-6">
          <h4 className="text-base font-semibold text-[#F4F5F2]">
            La TVA
          </h4>
          <p className="mt-3 text-base leading-relaxed text-[#B2BBB6]">
            Demandez si la TVA est récupérable. Une voiture de moins de 6 mois ou
            de moins de 6 000 km est traitée comme neuve. Hors Union européenne,
            comptez aussi la douane.
          </p>
        </div>

        <div className="rounded-xl border border-white/10 bg-[#0B0F0D] p-6">
          <h4 className="text-base font-semibold text-[#F4F5F2]">
            Les zones basses émissions
          </h4>
          <p className="mt-3 text-base leading-relaxed text-[#B2BBB6]">
            {market.lezNote}
          </p>
        </div>
      </div>

      <p className="text-sm leading-relaxed text-[#7F8A84] border-t border-white/8 pt-4">
        Les règles changent : vérifiez-les auprès des autorités avant d’acheter.
      </p>
    </div>
  );
}
