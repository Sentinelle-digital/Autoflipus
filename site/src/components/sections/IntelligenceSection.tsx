import { useState, useEffect, useRef } from 'react';
import gsap from 'gsap';
import { ScrollTrigger } from 'gsap/ScrollTrigger';
import { Play, RotateCcw } from 'lucide-react';

gsap.registerPlugin(ScrollTrigger);

const RAW_LISTING_SAMPLE = `Audi Q8 55 TFSI Quattro S-Line — 2021
58 400 km · Essence · Boîte auto · 340 ch
Prix affiché : 54 900 € (Düsseldorf, DE)
Carnet constructeur annoncé. Contact vendeur dispo.
Merci de préciser si vente export possible.`;

const AI_STEPS = [
  {
    title: 'Extraction d’informations d’annonces',
    description:
      'Transformation d’un texte brut ou d’une annonce partagée en fiche structurée (marque, modèle, année, kilométrage, motorisation, prix).',
  },
  {
    title: 'Analyse de véhicules',
    description:
      'Mise en regard du tarif affiché, des frais estimés, des scénarios de revente et des points de vigilance à contrôler.',
  },
  {
    title: 'Assistance à la recherche',
    description:
      'Clarification des critères de sourcing multi-marchés et préparation de requêtes ciblées pour gagner du temps.',
  },
  {
    title: 'Génération de négociations',
    description:
      'Rédaction de brouillons professionnels en français ou en néerlandais prêts à être ajustés avant envoi au vendeur.',
  },
];

const EXTRACTED_FIELDS = [
  { key: 'Véhicule', value: 'Audi Q8 55 TFSI Quattro S-Line' },
  { key: 'Année / Kilométrage', value: '2021 · 58 400 km' },
  { key: 'Marché détecté', value: 'DE · Düsseldorf' },
  { key: 'Prix d’entrée', value: '54 900 €' },
  { key: 'Points à vérifier', value: 'Teil I/II · COC · Statut TVA / Export' },
  { key: 'Message suggéré', value: 'Demande de disponibilité & prix export net (FR / DE / NL)' },
];

export function IntelligenceSection() {
  const sectionRef = useRef<HTMLElement>(null);
  const [phase, setPhase] = useState<'idle' | 'analyzing' | 'ready'>('ready');
  const [visibleCount, setVisibleCount] = useState(EXTRACTED_FIELDS.length);

  useEffect(() => {
    const prefersReduced = window.matchMedia(
      '(prefers-reduced-motion: reduce)'
    ).matches;
    if (prefersReduced || !sectionRef.current) return;

    const ctx = gsap.context(() => {
      gsap.from('.ai-reveal', {
        y: 22,
        opacity: 0,
        duration: 0.72,
        stagger: 0.08,
        ease: 'power2.out',
        clearProps: 'transform,opacity',
        scrollTrigger: {
          trigger: sectionRef.current,
          start: 'top 76%',
          once: true,
        },
      });
    }, sectionRef);

    return () => ctx.revert();
  }, []);

  const runDemo = () => {
    setPhase('analyzing');
    setVisibleCount(0);
    EXTRACTED_FIELDS.forEach((_, index) => {
      window.setTimeout(() => {
        setVisibleCount(index + 1);
        if (index === EXTRACTED_FIELDS.length - 1) {
          setPhase('ready');
        }
      }, 240 + index * 210);
    });
  };

  return (
    <section
      id="intelligence"
      ref={sectionRef}
      className="relative bg-[#070908] py-24 sm:py-32 hairline-t"
    >
      <div className="mx-auto max-w-[1380px] px-5 sm:px-8 lg:px-10">
        <div className="grid gap-10 lg:grid-cols-12 lg:items-end mb-14">
          <div className="lg:col-span-7">
            <p className="ai-reveal text-xs font-medium tracking-[0.06em] text-[#3FE0A3] mb-4">
              Assistance IA · Gemini
            </p>
            <h2 className="ai-reveal font-display text-[clamp(1.9rem,3.4vw,3.1rem)] font-semibold leading-[1.1] text-[#F4F5F2]">
              Une intelligence intégrée qui accélère l’analyse sans décider à votre place.
            </h2>
          </div>
          <div className="lg:col-span-5">
            <p className="ai-reveal text-base leading-relaxed text-[#B2BBB6]">
              Appuyée sur Firebase AI / Gemini côté infrastructure dédiée, l’IA
              assiste les tâches répétitives de lecture et de rédaction. Vous
              conservez la maîtrise intégrale de chaque vérification et de
              chaque engagement d’achat.
            </p>
          </div>
        </div>

        {/* Démonstration animée : texte brut -> fiche structurée */}
        <div className="ai-reveal rounded-2xl border border-white/10 bg-[#0D120F] overflow-hidden">
          <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 border-b border-white/8 px-6 py-4">
            <p className="text-xs text-[#9AA59F]">
              Simulation illustrative · Extraction vers fiche d’analyse structurée
            </p>
            <button
              type="button"
              onClick={runDemo}
              disabled={phase === 'analyzing'}
              className="inline-flex h-9 items-center justify-center gap-2 rounded-lg border border-white/14 bg-[#151B18] px-4 text-xs font-medium text-[#F4F5F2] hover:border-[#3FE0A3]/50 hover:text-[#3FE0A3] disabled:opacity-60 transition-colors whitespace-nowrap shrink-0"
            >
              {phase === 'analyzing' ? (
                <RotateCcw className="h-3.5 w-3.5 animate-spin" />
              ) : (
                <Play className="h-3.5 w-3.5" />
              )}
              <span>
                {phase === 'analyzing'
                  ? 'Structuration en cours...'
                  : 'Rejouer la démonstration'}
              </span>
            </button>
          </div>

          <div className="grid lg:grid-cols-12 divide-y lg:divide-y-0 lg:divide-x divide-white/8">
            <div className="lg:col-span-5 p-6 sm:p-8 flex flex-col justify-between">
              <div>
                <p className="text-xs font-medium text-[#7F8A84] mb-3">
                  Texte d’annonce collé ou partagé (exemple)
                </p>
                <pre className="whitespace-pre-wrap rounded-xl bg-[#070908] border border-white/8 p-5 font-mono text-xs leading-relaxed text-[#C7D0CB]">
                  {RAW_LISTING_SAMPLE}
                </pre>
              </div>
              <p className="mt-5 text-[11px] leading-relaxed text-[#7F8A84]">
                Aucune lecture automatique de conversations privées. L’utilisateur
                choisit volontairement le texte ou lien à partager.
              </p>
            </div>

            <div className="lg:col-span-7 p-6 sm:p-8">
              <p className="text-xs font-medium text-[#3FE0A3] mb-4">
                Sortie structurée pour relecture humaine
              </p>
              <dl className="divide-y divide-white/8">
                {EXTRACTED_FIELDS.map((field, index) => {
                  const shown = index < visibleCount;
                  return (
                    <div
                      key={field.key}
                      className={`py-3.5 flex flex-col sm:flex-row sm:items-baseline sm:justify-between gap-1 sm:gap-6 transition-all duration-300 ${
                        shown
                          ? 'opacity-100 translate-y-0'
                          : 'opacity-20 translate-y-1'
                      }`}
                    >
                      <dt className="text-xs text-[#8F9A94] shrink-0">
                        {field.key}
                      </dt>
                      <dd className="font-mono text-xs sm:text-sm text-[#F4F5F2] sm:text-right">
                        {shown ? field.value : '—'}
                      </dd>
                    </div>
                  );
                })}
              </dl>
            </div>
          </div>
        </div>

        {/* 4 usages réels documentés */}
        <div className="mt-14 grid gap-x-10 gap-y-8 sm:grid-cols-2 lg:grid-cols-4 border-t border-white/8 pt-10">
          {AI_STEPS.map((step, i) => (
            <div key={step.title} className="ai-reveal">
              <span className="font-mono text-xs text-[#3FE0A3] tabular-nums">
                0{i + 1}.
              </span>
              <h3 className="mt-2 text-base font-semibold text-[#F4F5F2]">
                {step.title}
              </h3>
              <p className="mt-2 text-sm leading-relaxed text-[#A3AEA8]">
                {step.description}
              </p>
            </div>
          ))}
        </div>
      </div>
    </section>
  );
}
