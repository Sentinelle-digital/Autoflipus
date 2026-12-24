import { useState } from 'react';
import { ArrowRight, AlertCircle, Check } from 'lucide-react';
import {
  CORRIDOR_GUIDES,
  IMPORT_EXPORT_STEPS,
  TAX_REGIMES,
} from '../../data/importExport';

export function ImportExportSection() {
  const [corridorId, setCorridorId] = useState(CORRIDOR_GUIDES[0].id);
  const corridor =
    CORRIDOR_GUIDES.find((c) => c.id === corridorId) ?? CORRIDOR_GUIDES[0];

  return (
    <section className="relative bg-[#070908] py-20 sm:py-28 hairline-t">
      <div className="mx-auto max-w-[1380px] px-5 sm:px-8 lg:px-10">
        {/* Intro métier import-export */}
        <div className="grid gap-8 lg:grid-cols-12 lg:items-end mb-14">
          <div className="lg:col-span-7">
            <p className="text-xs font-medium tracking-[0.06em] text-[#3FE0A3] mb-4">
              Expertise Import-Export
            </p>
            <h2 className="font-display text-[clamp(1.9rem,3.4vw,3.1rem)] font-semibold leading-[1.1] text-[#F4F5F2]">
              Maîtrisez chaque étape d’un achat transfrontalier sans angle mort.
            </h2>
          </div>
          <div className="lg:col-span-5">
            <p className="text-base leading-relaxed text-[#B2BBB6]">
              Acheter en Allemagne, aux Pays-Bas, au Luxembourg ou en Espagne
              pour revendre en Belgique ou en France demande une méthode
              rigoureuse : papiers d’origine, régime TVA, transport, quitus et
              mise en conformité locale.
            </p>
          </div>
        </div>

        {/* Sélecteur de couloir d'importation */}
        <div className="mb-8 flex flex-wrap gap-2">
          {CORRIDOR_GUIDES.map((item) => {
            const active = item.id === corridorId;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => setCorridorId(item.id)}
                className={`inline-flex h-11 items-center gap-2.5 rounded-lg border px-4 text-sm font-medium transition-colors whitespace-nowrap ${
                  active
                    ? 'border-[#3FE0A3]/60 bg-[#0F241C] text-[#3FE0A3]'
                    : 'border-white/10 bg-[#111613] text-[#A3AEA8] hover:border-white/25 hover:text-[#F4F5F2]'
                }`}
              >
                <span className="font-mono text-xs">{item.from}</span>
                <ArrowRight className="h-3.5 w-3.5" />
                <span className="font-mono text-xs">{item.to}</span>
              </button>
            );
          })}
        </div>

        {/* Fiche détaillée du couloir sélectionné */}
        <div className="rounded-2xl border border-white/10 bg-[#0E1310] overflow-hidden mb-16">
          <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3 border-b border-white/8 px-6 py-5">
            <div>
              <h3 className="font-display text-xl font-semibold text-[#F4F5F2]">
                Couloir {corridor.label}
              </h3>
              <p className="mt-1 text-xs text-[#3FE0A3]">{corridor.taxFocus}</p>
            </div>
            <div className="text-xs text-[#9AA59F] sm:text-right">
              <p>Délai habituel estimé</p>
              <p className="font-mono text-sm text-[#F4F5F2] mt-0.5">
                {corridor.typicalDays}
              </p>
            </div>
          </div>

          <div className="grid lg:grid-cols-12 divide-y lg:divide-y-0 lg:divide-x divide-white/8">
            <div className="lg:col-span-6 p-6 sm:p-8">
              <h4 className="text-sm font-semibold text-[#F4F5F2] mb-4">
                Pièces et formalités indispensables
              </h4>
              <ul className="space-y-3">
                {corridor.keyDocuments.map((doc) => (
                  <li key={doc} className="flex items-start gap-3 text-sm text-[#D8DFDB]">
                    <Check className="h-4 w-4 text-[#3FE0A3] shrink-0 mt-0.5" />
                    <span>{doc}</span>
                  </li>
                ))}
              </ul>

              <div className="mt-6 rounded-xl border border-amber-400/20 bg-amber-400/5 p-4 flex items-start gap-3">
                <AlertCircle className="h-4 w-4 text-amber-300 shrink-0 mt-0.5" />
                <p className="text-xs leading-relaxed text-[#D8D3C4]">
                  {corridor.warning}
                </p>
              </div>
            </div>

            <div className="lg:col-span-6 p-6 sm:p-8">
              <h4 className="text-sm font-semibold text-[#F4F5F2] mb-4">
                Postes de coûts à budgéter (ordres de grandeur indicatifs)
              </h4>
              <div className="divide-y divide-white/8 border-y border-white/8">
                {corridor.costBreakdown.map((row) => (
                  <div
                    key={row.item}
                    className="py-3.5 flex flex-col sm:flex-row sm:items-baseline sm:justify-between gap-1"
                  >
                    <div>
                      <p className="text-sm text-[#F4F5F2]">{row.item}</p>
                      <p className="text-[11px] text-[#7F8A84]">{row.note}</p>
                    </div>
                    <span className="font-mono text-xs sm:text-sm text-[#3FE0A3] whitespace-nowrap tabular-nums">
                      {row.estimate}
                    </span>
                  </div>
                ))}
              </div>
              <p className="mt-4 text-[11px] text-[#7F8A84]">
                Fourchettes indicatives susceptibles d’évoluer selon les tarifs
                transporteurs, régions, taxes CO₂ et réglementations en vigueur.
              </p>
            </div>
          </div>
        </div>

        {/* Parcours opérationnel en 5 étapes */}
        <div className="mb-16">
          <h3 className="font-display text-2xl font-semibold text-[#F4F5F2] mb-8">
            Le cycle complet d’un import automobile en 5 étapes
          </h3>
          <div className="divide-y divide-white/8 border-y border-white/8">
            {IMPORT_EXPORT_STEPS.map((st) => (
              <div
                key={st.step}
                className="py-7 grid gap-6 lg:grid-cols-12 items-start"
              >
                <div className="lg:col-span-4">
                  <p className="font-mono text-xs text-[#3FE0A3] tabular-nums">
                    Étape {st.step} · {st.duration}
                  </p>
                  <h4 className="mt-1.5 text-lg font-semibold text-[#F4F5F2]">
                    {st.title}
                  </h4>
                  <p className="mt-2 text-sm leading-relaxed text-[#9AA59F]">
                    {st.summary}
                  </p>
                </div>
                <div className="lg:col-span-8 lg:pl-8">
                  <ul className="space-y-2.5">
                    {st.checks.map((c) => (
                      <li
                        key={c}
                        className="flex items-start gap-3 text-sm text-[#D8DFDB]"
                      >
                        <Check className="h-4 w-4 text-[#3FE0A3] shrink-0 mt-0.5" />
                        <span>{c}</span>
                      </li>
                    ))}
                  </ul>
                </div>
              </div>
            ))}
          </div>
        </div>

        {/* 3 régimes fiscaux à connaître */}
        <div>
          <h3 className="font-display text-2xl font-semibold text-[#F4F5F2] mb-6">
            Les 3 régimes TVA & douane à distinguer
          </h3>
          <div className="grid gap-6 lg:grid-cols-3">
            {TAX_REGIMES.map((regime) => (
              <article
                key={regime.title}
                className="rounded-2xl border border-white/10 bg-[#111613] p-6 sm:p-7 flex flex-col justify-between"
              >
                <div>
                  <p className="text-xs font-mono text-[#3FE0A3] mb-2">
                    {regime.tag}
                  </p>
                  <h4 className="text-lg font-semibold text-[#F4F5F2]">
                    {regime.title}
                  </h4>
                  <p className="mt-3 text-sm leading-relaxed text-[#A8B3AD]">
                    {regime.description}
                  </p>
                </div>
                <p className="mt-5 pt-4 border-t border-white/8 text-xs text-[#8F9A94]">
                  {regime.caveat}
                </p>
              </article>
            ))}
          </div>
        </div>
      </div>
    </section>
  );
}
