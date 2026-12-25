import { useState } from 'react';
import { CORRIDOR_GUIDES, IMPORT_EXPORT_STEPS } from '../../data/importExport';
import { EUROPEAN_MARKETS } from '../../data/markets';
import { LANG, t } from '../../lib/i18n';
import { SectionTitle } from '../ui/SectionTitle';
import { TextTabs } from '../ui/TextTabs';

const COUNTRY = Object.fromEntries(EUROPEAN_MARKETS.map((m) => [m.code, m.name]));
const routeName = (from: string, to: string) => `${COUNTRY[from]}${t(' vers ')}${COUNTRY[to]}`;
const TABS = CORRIDOR_GUIDES.map((g) => ({ key: g.id, label: routeName(g.from, g.to) }));

export function ImportExportSection() {
  const [id, setId] = useState(LANG === 'nl' ? 'de-nl' : 'de-be');
  const guide = CORRIDOR_GUIDES.find((c) => c.id === id) ?? CORRIDOR_GUIDES[0];

  return (
    <>
      <section className="border-t border-white/9 bg-[#0C0F0D] py-20 sm:py-28">
        <div className="wrap">
          <SectionTitle
            title={t('Votre import, étape par étape.')}
            text={t('Choisissez votre trajet : vous voyez les papiers à réunir et les frais à prévoir.')}
          />
          <TextTabs label={t('Choisir un trajet')} tabs={TABS} active={id} onChange={setId} className="mt-12" />

          <div key={id} role="tabpanel" className="fade-in mt-10 grid gap-12 lg:grid-cols-2 lg:gap-16">
            <div>
              <h3 className="font-display text-2xl font-semibold text-white">{t('Les papiers à réunir')}</h3>
              <ul className="mt-5 text-base text-[#D5DCD8]">
                {guide.keyDocuments.map((doc) => (
                  <li key={doc} className="border-t border-white/9 py-3.5">{doc}</li>
                ))}
              </ul>
              <p className="mt-4 border-l-2 border-white/40 pl-4 text-base leading-relaxed text-white">{guide.warning}</p>
            </div>
            <div>
              <h3 className="font-display text-2xl font-semibold text-white">{t('Les frais à prévoir')}</h3>
              <dl className="mt-5">
                {guide.costBreakdown.map((row) => (
                  <div key={row.item} className="grid gap-1 border-t border-white/9 py-3.5 sm:grid-cols-[1fr_auto] sm:gap-x-6">
                    <dt className="text-base text-[#D5DCD8]">
                      {row.item}
                      <span className="block text-sm text-[#8F9A94]">{row.note}</span>
                    </dt>
                    <dd className="whitespace-nowrap text-base font-semibold tabular-nums text-white">{row.estimate}</dd>
                  </div>
                ))}
                <div className="flex justify-between gap-6 border-t border-white/30 py-3.5 text-base text-white">
                  <dt>{t('Délai habituel')}</dt>
                  <dd className="font-semibold">{guide.typicalDays}</dd>
                </div>
              </dl>
              <p className="mt-2 text-sm text-[#8F9A94]">{t('Montants indicatifs, à confirmer avant l’achat.')}</p>
            </div>
          </div>
        </div>
      </section>

      <section className="bg-[#EFF1EC] py-20 text-[#0B0F0D] sm:py-28">
        <div className="wrap">
          <SectionTitle title={t('De l’annonce au stock en cinq étapes')} />
          <ol className="mt-12 border-t border-[#0B0F0D]">
            {IMPORT_EXPORT_STEPS.map((step) => (
              <li key={step.step} className="grid gap-6 border-b border-[#0B0F0D]/15 py-8 lg:grid-cols-12 lg:gap-10">
                <div className="lg:col-span-5">
                  <h3 className="font-display text-2xl font-semibold">{step.title}</h3>
                  <p className="mt-1 text-sm text-[#5A655F]">{step.duration}</p>
                  <p className="mt-3 text-base leading-relaxed text-[#38423D]">{step.summary}</p>
                </div>
                <ul className="list-disc space-y-2 pl-5 text-base text-[#38423D] marker:text-[#8F9A94] lg:col-span-7">
                  {step.checks.map((check) => (
                    <li key={check}>{check}</li>
                  ))}
                </ul>
              </li>
            ))}
          </ol>
        </div>
      </section>
    </>
  );
}
