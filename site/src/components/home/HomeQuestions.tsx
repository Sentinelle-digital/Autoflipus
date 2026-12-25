import { FAQ_ITEMS } from '../../data/faq';
import { localPath, t } from '../../lib/i18n';
import type { AppRoute } from '../navigation/Header';

const PICKED = ['profitability', 'web', 'pro-charge', 'private-messages'];

export function HomeQuestions({ onNavigate }: { onNavigate: (route: AppRoute) => void }) {
  return (
    <section className="border-t border-white/9 bg-[#070908] py-20 sm:py-28">
      <div className="wrap grid gap-12 lg:grid-cols-12">
        <div className="reveal lg:col-span-4">
          <h2 className="font-display text-[clamp(2rem,3.7vw,3.35rem)] font-semibold leading-[1.06] tracking-[-0.035em]">{t('Ce qu’on nous demande.')}</h2>
          <a
            href={localPath('/faq')}
            onClick={(e) => {
              e.preventDefault();
              onNavigate('/faq');
            }}
            className="btn-ghost mt-8"
          >
            {t('Toutes les questions')}
          </a>
        </div>
        <dl className="reveal grid gap-x-10 sm:grid-cols-2 lg:col-span-8">
          {FAQ_ITEMS.filter((item) => PICKED.includes(item.id)).map((item) => (
            <div key={item.id} className="border-t border-white/9 py-6">
              <dt className="font-display text-xl font-semibold text-white">{item.question}</dt>
              <dd className="mt-3 text-base leading-relaxed text-[#B2BBB6]">{item.answer}</dd>
            </div>
          ))}
        </dl>
      </div>
    </section>
  );
}
