import { useEffect, useRef, useState } from 'react';
import gsap from 'gsap';
import { ArrowRight, ChevronDown } from 'lucide-react';
import { ASSETS } from '../../data/assets';
import { HeroScene3D } from './HeroScene3D';
import { SafeImage } from '../ui/SafeImage';
import { scrollToTarget } from '../../hooks/useSmoothScroll';
import type { AccessModalMode } from '../ui/EarlyAccessModal';

interface HeroSectionProps {
  onOpenModal: (mode: AccessModalMode) => void;
  onExploreProduct?: () => void;
}

const HERO_ANALYTICS = [
  { label: 'Prix d’achat exemple', value: '54 900 €', note: 'Marché DE' },
  { label: 'Revente estimée', value: '62 800 €', note: 'Scénario réaliste' },
  { label: 'Marge nette projetée', value: '+5 300 €', note: 'Frais déduits' },
  { label: 'Score de risque', value: '18 / 100', note: 'Vigilance faible' },
];

export function HeroSection({ onOpenModal, onExploreProduct }: HeroSectionProps) {
  const sectionRef = useRef<HTMLElement>(null);
  const [viewMode, setViewMode] = useState<'studio' | '3d'>('studio');
  const [webglFailed, setWebglFailed] = useState(false);

  useEffect(() => {
    const prefersReduced = window.matchMedia(
      '(prefers-reduced-motion: reduce)'
    ).matches;
    if (prefersReduced || !sectionRef.current) return;

    const ctx = gsap.context(() => {
      gsap.from('.hero-stagger', {
        y: 22,
        opacity: 0,
        duration: 0.78,
        stagger: 0.08,
        ease: 'power3.out',
        clearProps: 'transform,opacity',
      });
    }, sectionRef);

    return () => ctx.revert();
  }, []);

  const show3d = viewMode === '3d' && !webglFailed;

  return (
    <section
      id="hero"
      ref={sectionRef}
      className="relative min-h-[100svh] flex flex-col justify-between overflow-hidden bg-[#070908] pt-24 pb-10"
    >
      {/* Arrière-plan immersif : Photographie studio ou scène 3D WebGL Three.js */}
      <div className="absolute inset-0 z-0">
        {show3d ? (
          <HeroScene3D onUnavailable={() => setWebglFailed(true)} />
        ) : (
          <SafeImage
            src={ASSETS.heroCoupe}
            alt="Coupé GT européen noir obsidienne dans un studio architectural avec reflet vert Mojito Night"
            loading="eager"
            className="h-full w-full object-cover object-[68%_50%]"
          />
        )}

        {/* Scrim mesuré garantissant le contraste WCAG sans écraser le véhicule */}
        <div
          aria-hidden="true"
          className="absolute inset-0 bg-gradient-to-r from-[#070908]/95 via-[#070908]/68 to-[#070908]/25"
        />
        <div
          aria-hidden="true"
          className="absolute inset-0 bg-gradient-to-t from-[#070908] via-transparent to-[#070908]/55"
        />
      </div>

      {/* Contenu principal éditorial */}
      <div className="relative z-10 mx-auto w-full max-w-[1380px] flex-1 flex flex-col justify-center px-5 sm:px-8 lg:px-10 py-12 lg:py-16">
        <div className="max-w-2xl">
          <p className="hero-stagger text-xs font-medium tracking-[0.06em] text-[#3FE0A3] mb-5">
            Copilote automobile européen · BE · NL · LU · FR · DE · ES
          </p>

          <h1 className="hero-stagger font-display text-[clamp(2.35rem,4.6vw,4.15rem)] font-semibold leading-[1.06] tracking-[-0.03em] text-[#F4F5F2]">
            L’intelligence derrière chaque opportunité automobile.
          </h1>

          <p className="hero-stagger mt-6 max-w-xl text-base sm:text-lg leading-relaxed text-[#C2CBC6]">
            Sourcing européen, analyse de rentabilité et gestion automobile
            réunis dans un seul copilote intelligent.
          </p>

          <div className="hero-stagger mt-9 flex flex-wrap items-center gap-4">
            <button
              type="button"
              onClick={() => onOpenModal('discover')}
              className="inline-flex h-12 items-center justify-center gap-2.5 rounded-lg bg-[#3FE0A3] px-6 text-sm font-semibold text-[#070908] hover:bg-[#62E8B5] transition-colors whitespace-nowrap shrink-0"
            >
              <span>Découvrir Flipus</span>
              <ArrowRight className="h-4 w-4" />
            </button>

            <button
              type="button"
              onClick={() =>
                onExploreProduct ? onExploreProduct() : scrollToTarget('#marche-autrement')
              }
              className="inline-flex h-12 items-center justify-center gap-2 rounded-lg border border-white/18 bg-[#070908]/75 px-6 text-sm font-medium text-[#F4F5F2] hover:border-white/38 hover:bg-[#111613] transition-colors whitespace-nowrap shrink-0"
            >
              <span>Explorer les fonctionnalités</span>
            </button>
          </div>

          {/* Sélecteur discret Vue Studio / Scène 3D interactive */}
          {!webglFailed ? (
            <div className="hero-stagger mt-8 inline-flex items-center gap-1 rounded-lg border border-white/10 bg-[#0C0F0D]/85 p-1">
              <button
                type="button"
                onClick={() => setViewMode('studio')}
                className={`rounded-md px-3.5 py-1.5 text-xs font-medium transition-colors whitespace-nowrap ${
                  viewMode === 'studio'
                    ? 'bg-[#1D2521] text-[#F4F5F2]'
                    : 'text-[#8F9A94] hover:text-[#F4F5F2]'
                }`}
              >
                Vue studio
              </button>
              <button
                type="button"
                onClick={() => setViewMode('3d')}
                className={`rounded-md px-3.5 py-1.5 text-xs font-medium transition-colors whitespace-nowrap ${
                  viewMode === '3d'
                    ? 'bg-[#1D2521] text-[#3FE0A3]'
                    : 'text-[#8F9A94] hover:text-[#F4F5F2]'
                }`}
              >
                Scène 3D interactive
              </button>
            </div>
          ) : null}
        </div>
      </div>

      {/* Bandeau inférieur d'indicateurs analytiques explicitement fictifs */}
      <div className="relative z-10 mx-auto w-full max-w-[1380px] px-5 sm:px-8 lg:px-10">
        <div className="rounded-xl border border-white/10 bg-[#0B0F0D]/90 overflow-hidden">
          <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-1 px-5 py-2.5 border-b border-white/8 text-[11px] text-[#8F9A94]">
            <span>Exemple fictif d’analyse avant achat · Audi Q8 55 TFSI (démonstration)</span>
            <button
              type="button"
              onClick={() => scrollToTarget('#marche-autrement')}
              className="hidden sm:inline-flex items-center gap-1.5 text-[#B2BBB6] hover:text-[#3FE0A3] transition-colors whitespace-nowrap"
            >
              <span>Défiler</span>
              <ChevronDown className="h-3.5 w-3.5" />
            </button>
          </div>
          <div className="grid grid-cols-2 lg:grid-cols-4 divide-y lg:divide-y-0 lg:divide-x divide-white/8">
            {HERO_ANALYTICS.map((metric) => (
              <div key={metric.label} className="px-5 py-4">
                <p className="text-xs text-[#8F9A94]">{metric.label}</p>
                <p
                  className={`mt-1 font-mono text-lg sm:text-xl font-medium tabular-nums ${
                    metric.value.startsWith('+')
                      ? 'text-[#3FE0A3]'
                      : 'text-[#F4F5F2]'
                  }`}
                >
                  {metric.value}
                </p>
                <p className="mt-0.5 text-[11px] text-[#7F8A84]">{metric.note}</p>
              </div>
            ))}
          </div>
        </div>
      </div>
    </section>
  );
}
