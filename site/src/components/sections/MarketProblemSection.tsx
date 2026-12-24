import { useEffect, useRef } from 'react';
import gsap from 'gsap';
import { ScrollTrigger } from 'gsap/ScrollTrigger';
import { ArrowDownRight } from 'lucide-react';

gsap.registerPlugin(ScrollTrigger);

const FRAGMENTED_STEPS = [
  {
    index: '01',
    title: 'Portails dispersés',
    detail: 'Ouvrir six sites différents selon chaque pays et perdre le fil des annonces vues.',
  },
  {
    index: '02',
    title: 'Comparaisons multi-pays',
    detail: 'Confronter des annonces en français, néerlandais ou allemand aux normes variables.',
  },
  {
    index: '03',
    title: 'Calculs de frais isolés',
    detail: 'Estimer le transport, l’importation, la TVA ou la remise en état sur des feuilles séparées.',
  },
  {
    index: '04',
    title: 'Estimation de revente incertaine',
    detail: 'Décider d’un prix plafond sans confronter rapidement scénario prudent et réaliste.',
  },
  {
    index: '05',
    title: 'Vérifications manuelles',
    detail: 'Recouper les signaux de risque, les documents et l’historique sous contrainte de temps.',
  },
  {
    index: '06',
    title: 'Suivi éparpillé',
    detail: 'Gérer ses opportunités, dépenses, notes et stock entre messages et fichiers isolés.',
  },
];

const UNIFIED_PILLARS = [
  'Un point d’entrée structuré pour le sourcing multi-marchés',
  'Une analyse de rentabilité homogène avant toute offre',
  'Des repères de vigilance anti-arnaque et d’importation intégrés',
  'Un portefeuille de stock, dépenses, notes et export CSV réunis',
];

export function MarketProblemSection() {
  const sectionRef = useRef<HTMLElement>(null);

  useEffect(() => {
    const prefersReduced = window.matchMedia(
      '(prefers-reduced-motion: reduce)'
    ).matches;
    if (prefersReduced || !sectionRef.current) return;

    const ctx = gsap.context(() => {
      gsap.from('.mp-reveal', {
        y: 24,
        opacity: 0,
        duration: 0.72,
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
      id="marche-autrement"
      ref={sectionRef}
      className="relative bg-[#070908] py-24 sm:py-32 hairline-t"
    >
      <div className="mx-auto max-w-[1380px] px-5 sm:px-8 lg:px-10">
        {/* En-tête éditorial */}
        <div className="grid gap-8 lg:grid-cols-12 lg:items-end">
          <div className="lg:col-span-7">
            <p className="mp-reveal text-xs font-medium tracking-[0.06em] text-[#3FE0A3] mb-4">
              Le marché automobile, autrement
            </p>
            <h2 className="mp-reveal font-display text-[clamp(1.9rem,3.4vw,3.1rem)] font-semibold leading-[1.1] text-[#F4F5F2]">
              Passer d’une recherche dispersée à un processus structuré.
            </h2>
          </div>
          <div className="lg:col-span-5">
            <p className="mp-reveal text-base leading-relaxed text-[#B2BBB6]">
              En achat-revente automobile, la marge se joue avant la signature.
              Multiplier les onglets, les notes volantes et les calculs
              approximatifs ralentit chaque décision et expose à l’erreur.
            </p>
          </div>
        </div>

        {/* Avant : Fragmentation en grille éditoriale sobre */}
        <div className="mt-16 grid gap-x-10 gap-y-0 sm:grid-cols-2 lg:grid-cols-3 border-t border-white/10">
          {FRAGMENTED_STEPS.map((item) => (
            <div
              key={item.index}
              className="mp-reveal border-b border-white/8 py-7 flex flex-col justify-between"
            >
              <div>
                <span className="font-mono text-xs text-[#7F8A84] tabular-nums">
                  {item.index}.
                </span>
                <h3 className="mt-2.5 text-lg font-semibold text-[#F4F5F2]">
                  {item.title}
                </h3>
                <p className="mt-2 text-sm leading-relaxed text-[#A3AEA8]">
                  {item.detail}
                </p>
              </div>
            </div>
          ))}
        </div>

        {/* Transition narrative vers la solution centralisée */}
        <div className="mp-reveal mt-16 grid gap-8 lg:grid-cols-12 rounded-2xl border border-white/10 bg-[#0E1310] p-7 sm:p-10 lg:p-12">
          <div className="lg:col-span-6 flex flex-col justify-between">
            <div>
              <div className="inline-flex items-center gap-2 text-xs font-medium text-[#3FE0A3] mb-3">
                <ArrowDownRight className="h-4 w-4" />
                <span>La méthode Flipus</span>
              </div>
              <h3 className="font-display text-2xl sm:text-3xl font-semibold leading-tight text-[#F4F5F2]">
                Trouvez les bonnes opportunités. Analysez avant d’acheter. Pilotez votre activité avec intelligence.
              </h3>
            </div>
            <p className="mt-6 text-sm leading-relaxed text-[#A3AEA8]">
              Conçue comme une application Android native (Kotlin, Jetpack Compose),
              Flipus rassemble dans un environnement cohérent les étapes
              essentielles de votre métier, sans remplacer votre jugement.
            </p>
          </div>

          <div className="lg:col-span-6 flex flex-col justify-center lg:pl-10 lg:hairline-l">
            <ul className="divide-y divide-white/8">
              {UNIFIED_PILLARS.map((pillar, idx) => (
                <li
                  key={pillar}
                  className="py-4 first:pt-0 last:pb-0 flex items-baseline gap-4"
                >
                  <span className="font-mono text-xs text-[#3FE0A3] tabular-nums shrink-0">
                    0{idx + 1}
                  </span>
                  <span className="text-sm sm:text-base text-[#E6EAE7]">
                    {pillar}
                  </span>
                </li>
              ))}
            </ul>
          </div>
        </div>
      </div>
    </section>
  );
}
