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
            className={`h-9 rounded-lg border px-3.5 text-xs font-medium transition-colors whitespace-nowrap ${
              m.code === marketCode
                ? 'border-[#3FE0A3]/60 bg-[#0F241C] text-[#3FE0A3]'
                : 'border-white/10 bg-[#0B0F0D] text-[#A3AEA8] hover:text-[#F4F5F2]'
            }`}
          >
            {m.code} · {m.name}
          </button>
        ))}
      </div>

      <div className="grid gap-6 lg:grid-cols-3">
        <div className="rounded-xl border border-white/10 bg-[#0B0F0D] p-6">
          <p className="text-xs font-medium text-[#3FE0A3] mb-2">
            Formalités par marché ({market.code})
          </p>
          <h4 className="text-base font-semibold text-[#F4F5F2]">
            Dossier administratif d’origine
          </h4>
          <p className="mt-3 text-sm leading-relaxed text-[#B2BBB6]">
            {market.importNote}
          </p>
        </div>

        <div className="rounded-xl border border-white/10 bg-[#0B0F0D] p-6">
          <p className="text-xs font-medium text-[#3FE0A3] mb-2">
            Fiscalité & hors UE
          </p>
          <h4 className="text-base font-semibold text-[#F4F5F2]">
            TVA & droits de douane hors UE
          </h4>
          <p className="mt-3 text-sm leading-relaxed text-[#B2BBB6]">
            En intra-UE, vérifier la distinction entre régime TVA sur marge et
            véhicule neuf (&lt; 6 mois ou &lt; 6 000 km). Pour tout achat hors
            Union européenne, anticiper les droits de douane, la TVA à
            l’importation et la réception individuelle.
          </p>
        </div>

        <div className="rounded-xl border border-white/10 bg-[#0B0F0D] p-6">
          <p className="text-xs font-medium text-[#3FE0A3] mb-2">
            Restrictions urbaines
          </p>
          <h4 className="text-base font-semibold text-[#F4F5F2]">
            Zones à faibles émissions (LEZ)
          </h4>
          <p className="mt-3 text-sm leading-relaxed text-[#B2BBB6]">
            {market.lezNote} Vérifier la norme Euro exacte inscrite sur le
            certificat de conformité (COC) avant la revente urbaine.
          </p>
        </div>
      </div>

      <p className="text-xs leading-relaxed text-[#7F8A84] border-t border-white/8 pt-4">
        Les informations réglementaires, fiscales et environnementales (TVA,
        droits de douane hors UE, malus, LEZ) peuvent évoluer rapidement selon
        chaque juridiction et doivent toujours être vérifiées auprès des
        autorités officielles ou de votre conseiller avant transaction.
      </p>
    </div>
  );
}
