import { useState } from 'react';
import { ChevronDown } from 'lucide-react';
import { FAQ_ITEMS } from '../../data/faq';

export function FaqSection() {
  const [openId, setOpenId] = useState<string | null>(FAQ_ITEMS[0].id);

  return (
    <section id="faq" className="bg-[#070908] py-16 sm:py-24">
      <div className="mx-auto max-w-4xl divide-y divide-white/12 px-5 sm:px-8">
        {FAQ_ITEMS.map((item) => {
          const isOpen = openId === item.id;
          return (
            <div key={item.id}>
              <button
                type="button"
                aria-expanded={isOpen}
                aria-controls={`faq-panel-${item.id}`}
                onClick={() => setOpenId(isOpen ? null : item.id)}
                className="group flex min-h-[72px] w-full items-center justify-between gap-6 py-6 text-left"
              >
                <span className="font-display text-xl font-bold tracking-[-0.02em] text-white transition-colors group-hover:text-[#3FE0A3] sm:text-2xl">
                  {item.question}
                </span>
                <ChevronDown
                  className={`h-6 w-6 shrink-0 transition-transform duration-200 ${
                    isOpen ? 'rotate-180 text-[#3FE0A3]' : 'text-[#8F9A94]'
                  }`}
                />
              </button>
              {isOpen ? (
                <p id={`faq-panel-${item.id}`} className="fade-in max-w-2xl pb-8 text-lg leading-relaxed text-[#C2CBC6]">
                  {item.answer}
                </p>
              ) : null}
            </div>
          );
        })}
      </div>
    </section>
  );
}
