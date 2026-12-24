import { useState } from 'react';
import { ChevronDown } from 'lucide-react';
import { FAQ_ITEMS } from '../../data/faq';

export function FaqSection() {
  const [openId, setOpenId] = useState<string | null>(FAQ_ITEMS[0].id);

  return (
    <section
      id="faq"
      className="relative bg-[#0C0F0D] py-24 sm:py-32 hairline-t"
    >
      <div className="mx-auto max-w-[1380px] px-5 sm:px-8 lg:px-10">
        <div className="grid gap-12 lg:grid-cols-12">
          <div className="lg:col-span-4">
            <p className="text-xs font-medium tracking-[0.06em] text-[#3FE0A3] mb-4">
              Questions fréquentes
            </p>
            <h2 className="font-display text-[clamp(1.9rem,3vw,2.6rem)] font-semibold leading-[1.12] text-[#F4F5F2]">
              Des réponses directes sur le produit réel.
            </h2>
            <p className="mt-4 text-sm leading-relaxed text-[#A3AEA8]">
              Tout ce qu’il faut savoir sur le périmètre européen, les limites
              actuelles, l’offre Gratuit et l’avancement des fonctions Pro et
              Business.
            </p>
          </div>

          <div className="lg:col-span-8 divide-y divide-white/10 border-y border-white/10">
            {FAQ_ITEMS.map((item) => {
              const isOpen = openId === item.id;
              return (
                <div key={item.id}>
                  <button
                    type="button"
                    aria-expanded={isOpen}
                    aria-controls={`faq-panel-${item.id}`}
                    onClick={() => setOpenId(isOpen ? null : item.id)}
                    className="flex w-full min-h-[60px] items-center justify-between gap-6 py-5 text-left group"
                  >
                    <span className="text-base sm:text-lg font-medium text-[#F4F5F2] group-hover:text-[#3FE0A3] transition-colors">
                      {item.question}
                    </span>
                    <ChevronDown
                      className={`h-5 w-5 text-[#7F8A84] shrink-0 transition-transform duration-200 ${
                        isOpen ? 'rotate-180 text-[#3FE0A3]' : ''
                      }`}
                    />
                  </button>
                  {isOpen ? (
                    <div
                      id={`faq-panel-${item.id}`}
                      className="pb-6 pr-8 text-sm sm:text-base leading-relaxed text-[#B2BBB6]"
                    >
                      {item.answer}
                    </div>
                  ) : null}
                </div>
              );
            })}
          </div>
        </div>
      </div>
    </section>
  );
}
