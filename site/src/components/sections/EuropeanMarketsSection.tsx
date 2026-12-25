import { useState } from 'react';
import { EUROPEAN_MARKETS, type MarketCode } from '../../data/markets';
import { SOURCES_BY_COUNTRY } from '../../data/sources';
import { LANG, t } from '../../lib/i18n';
import { TextTabs } from '../ui/TextTabs';

const TABS = EUROPEAN_MARKETS.map((m) => ({ key: m.code, label: m.name }));

export function EuropeanMarketsSection() {
  const [code, setCode] = useState<MarketCode>(LANG === 'nl' ? 'NL' : 'BE');
  const market = EUROPEAN_MARKETS.find((m) => m.code === code) ?? EUROPEAN_MARKETS[0];
  const sites = SOURCES_BY_COUNTRY.find((s) => s.country === market.name)?.sites ?? [];

  const facts = [
    [t('Papiers à vérifier'), market.importNote],
    [t('Zones basses émissions'), market.lezNote],
    [t('On y trouve surtout'), market.typicalCategories],
    [t('Sites lus par l’application'), sites.join(', ')],
  ];

  return (
    <section id="marches" className="bg-[#070908] pb-20 pt-6 sm:pb-28">
      <div className="wrap">
        <TextTabs label={t('Choisir un marché européen')} tabs={TABS} active={code} onChange={setCode} />
        <div key={code} role="tabpanel" className="fade-in mt-12 grid gap-12 lg:grid-cols-12 lg:gap-16">
          <div className="lg:col-span-5">
            <h2 className="font-display text-[clamp(2.4rem,4.6vw,4rem)] font-semibold leading-none tracking-[-0.04em] text-white">{market.name}</h2>
            <p className="mt-6 text-lg leading-relaxed text-[#B2BBB6]">{market.summary}</p>
            <ul className="mt-8 text-base text-white">
              {market.keyPoints.map((point) => (
                <li key={point} className="border-t border-white/9 py-3.5">{point}</li>
              ))}
            </ul>
          </div>
          <dl className="lg:col-span-7">
            {facts.map(([label, value]) => (
              <div key={label} className="grid gap-2 border-t border-white/9 py-6 sm:grid-cols-3 sm:gap-8">
                <dt className="text-base font-semibold text-white">{label}</dt>
                <dd className="text-base leading-relaxed text-[#B2BBB6] sm:col-span-2">{value}</dd>
              </div>
            ))}
          </dl>
        </div>
      </div>
    </section>
  );
}
