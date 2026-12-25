import { useState } from 'react';
import { ChevronDown } from 'lucide-react';
import { FAQ_ITEMS } from '../../data/faq';
import { t } from '../../lib/i18n';

const GROUPS = [
  { title: t('L’application'), ids: ['what-is', 'access', 'web', 'language'] },
  { title: t('Recherche et marge'), ids: ['countries', 'profitability'] },
  { title: t('Sécurité'), ids: ['anti-scam', 'dutch-plate', 'private-messages'] },
  { title: t('Formules et essai'), ids: ['free-plan', 'pro-trial', 'pro-charge', 'pro-plan', 'business'] },
];

export function FaqSection() {
  const [openId, setOpenId] = useState<string | null>(FAQ_ITEMS[0].id);

  return (
    <section id="faq" className="bg-[#070908] py-16 sm:py-24">
      <div className="wrap">
        {GROUPS.map((group) => (
          <div key={group.title} className="grid gap-4 border-t border-white/25 py-10 lg:grid-cols-12 lg:gap-10">
            <h2 className="font-display text-2xl font-semibold text-white lg:col-span-4 lg:pt-4">{group.title}</h2>
            <div className="divide-y divide-white/9 lg:col-span-8">
              {FAQ_ITEMS.filter((item) => group.ids.includes(item.id)).map((item) => {
                const isOpen = openId === item.id;
                return (
                  <div key={item.id}>
                    <h3>
                      <button
                        type="button"
                        aria-expanded={isOpen}
                        aria-controls={`faq-panel-${item.id}`}
                        onClick={() => setOpenId(isOpen ? null : item.id)}
                        className="flex min-h-[64px] w-full items-center justify-between gap-6 py-4 text-left"
                      >
                        <span className="font-sans text-lg font-semibold tracking-normal text-white sm:text-xl">{item.question}</span>
                        <ChevronDown
                          className={`h-5 w-5 shrink-0 text-[#8F9A94] transition-transform duration-200 ${isOpen ? 'rotate-180' : ''}`}
                        />
                      </button>
                    </h3>
                    {isOpen ? (
                      <p id={`faq-panel-${item.id}`} className="fade-in max-w-2xl pb-7 text-lg leading-relaxed text-[#B2BBB6]">
                        {item.answer}
                      </p>
                    ) : null}
                  </div>
                );
              })}
            </div>
          </div>
        ))}
      </div>
    </section>
  );
}
