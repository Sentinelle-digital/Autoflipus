import { ArrowRight } from 'lucide-react';
import { CORRIDOR_GUIDES } from '../../data/importExport';
import { EUROPEAN_MARKETS } from '../../data/markets';
import { localPath, t } from '../../lib/i18n';
import type { AppRoute } from '../navigation/Header';
import { SectionTitle } from '../ui/SectionTitle';

const COUNTRY = Object.fromEntries(EUROPEAN_MARKETS.map((m) => [m.code, m.name]));

export function HomeRoutes({ onNavigate }: { onNavigate: (route: AppRoute) => void }) {
  return (
    <section className="border-t border-white/9 bg-[#070908] py-20 sm:py-28">
      <div className="wrap">
        <SectionTitle
          title={t('Acheter à l’étranger, sans improviser.')}
          text={t('Pour chaque trajet : les papiers à réunir, les frais à prévoir et le délai habituel.')}
        />
        <ul className="reveal mt-12 border-t border-white/25">
          {CORRIDOR_GUIDES.map((guide) => (
            <li key={guide.id} className="grid gap-x-10 gap-y-3 border-b border-white/9 py-6 lg:grid-cols-12">
              <p className="flex flex-wrap items-center gap-x-3 font-display text-xl font-semibold text-white lg:col-span-4">
                {COUNTRY[guide.from]}
                <ArrowRight className="h-4 w-4 text-[#8F9A94]" aria-label={t('vers')} />
                {COUNTRY[guide.to]}
              </p>
              <p className="text-base leading-relaxed text-[#B2BBB6] lg:col-span-5">{guide.warning}</p>
              <div className="lg:col-span-3 lg:text-right">
                <p className="text-sm text-[#8F9A94]">{t('Délai habituel')}</p>
                <p className="text-base text-white">{guide.typicalDays}</p>
              </div>
            </li>
          ))}
        </ul>
        <a
          href={localPath('/marches')}
          onClick={(e) => {
            e.preventDefault();
            onNavigate('/marches');
          }}
          className="btn-ghost mt-10"
        >
          {t('Voir les démarches par pays')}
        </a>
      </div>
    </section>
  );
}
