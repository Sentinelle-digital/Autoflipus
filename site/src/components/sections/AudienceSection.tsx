import { useEffect, useRef } from 'react';
import gsap from 'gsap';
import { ScrollTrigger } from 'gsap/ScrollTrigger';

gsap.registerPlugin(ScrollTrigger);

const AUDIENCES = [
  {
    index: '01',
    title: 'Marchands automobiles',
    lead: 'Structurez le sourcing quotidien et la rotation de votre parc.',
    body: 'Centralisez vos critères multi-marchés, suivez chaque dépense de remise en état et conservez une visibilité claire sur la marge nette par véhicule.',
    span: 'lg:col-span-7',
  },
  {
    index: '02',
    title: 'Professionnels de l’import-export',
    lead: 'Fiabilisez vos calculs transfrontaliers.',
    body: 'Intégrez les frais d’acheminement, les repères TVA/BPM et les formalités BE, NL, LU, FR, DE ou ES avant de bloquer un acompte.',
    span: 'lg:col-span-5',
  },
  {
    index: '03',
    title: 'Acheteurs-revendeurs indépendants',
    lead: 'Décidez vite sans céder à l’approximation.',
    body: 'Utilisez le simulateur de scénarios et les messages de négociation FR/NL directement sur le terrain depuis votre smartphone Android.',
    span: 'lg:col-span-4',
  },
  {
    index: '04',
    title: 'Semi-professionnels',
    lead: 'Passez du tableur isolé à un outil dédié.',
    body: 'Encadrez vos achats avec des plafonds d’acquisition clairs, un radar de vigilance et un historique de transactions exportable en CSV.',
    span: 'lg:col-span-4',
  },
  {
    index: '05',
    title: 'Passionnés structurés',
    lead: 'Pilotez une activité d’achat-revente maîtrisée.',
    body: 'L’offre Gratuit fournit déjà un socle local complet pour analyser des opportunités sélectionnées et garder un suivi rigoureux.',
    span: 'lg:col-span-4',
  },
];

export function AudienceSection() {
  const sectionRef = useRef<HTMLElement>(null);

  useEffect(() => {
    const prefersReduced = window.matchMedia(
      '(prefers-reduced-motion: reduce)'
    ).matches;
    if (prefersReduced || !sectionRef.current) return;

    const ctx = gsap.context(() => {
      gsap.from('.aud-reveal', {
        y: 20,
        opacity: 0,
        duration: 0.68,
        stagger: 0.07,
        ease: 'power2.out',
        clearProps: 'transform,opacity',
        scrollTrigger: {
          trigger: sectionRef.current,
          start: 'top 78%',
          once: true,
        },
      });
    }, sectionRef);

    return () => ctx.revert();
  }, []);

  return (
    <section
      id="pour-qui"
      ref={sectionRef}
      className="relative bg-[#0C0F0D] py-24 sm:py-32 hairline-t"
    >
      <div className="mx-auto max-w-[1380px] px-5 sm:px-8 lg:px-10">
        <div className="max-w-2xl mb-14">
          <p className="aud-reveal text-xs font-medium tracking-[0.06em] text-[#3FE0A3] mb-4">
            Pour qui ?
          </p>
          <h2 className="aud-reveal font-display text-[clamp(1.9rem,3.4vw,3.1rem)] font-semibold leading-[1.1] text-[#F4F5F2]">
            Conçu pour les acteurs exigeants de l’achat-revente automobile.
          </h2>
        </div>

        {/* Compositions éditoriales asymétriques sans témoignages inventés */}
        <div className="grid gap-6 lg:grid-cols-12">
          {AUDIENCES.map((item) => (
            <article
              key={item.index}
              className={`aud-reveal ${item.span} rounded-2xl border border-white/8 bg-[#111613] p-7 sm:p-8 flex flex-col justify-between transition-colors hover:border-white/18`}
            >
              <div>
                <span className="font-mono text-xs text-[#7F8A84] tabular-nums">
                  {item.index}.
                </span>
                <h3 className="mt-3 font-display text-xl sm:text-2xl font-semibold text-[#F4F5F2]">
                  {item.title}
                </h3>
                <p className="mt-2 text-sm font-medium text-[#3FE0A3]">
                  {item.lead}
                </p>
                <p className="mt-4 text-sm leading-relaxed text-[#A8B3AD]">
                  {item.body}
                </p>
              </div>
            </article>
          ))}
        </div>
      </div>
    </section>
  );
}
