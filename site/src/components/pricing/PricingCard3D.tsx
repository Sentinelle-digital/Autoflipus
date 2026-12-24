import { useRef, useState } from 'react';
import { Check, Clock, ArrowRight } from 'lucide-react';
import type { PricingPlan } from '../../data/pricing';

interface PricingCard3DProps {
  plan: PricingPlan;
  onAction: (action: PricingPlan['ctaAction']) => void;
}

/**
 * Carte tarifaire 3D interactive réagissant au curseur et au doigt (pointer events),
 * avec effet de halo lumineux animé en arrière-plan et reflet spéculaire dynamique.
 */
export function PricingCard3D({ plan, onAction }: PricingCard3DProps) {
  const cardRef = useRef<HTMLDivElement>(null);
  const [tilt, setTilt] = useState({ rx: 0, ry: 0, gx: 50, gy: 35, active: false });

  const handlePointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    const el = cardRef.current;
    if (!el) return;
    const rect = el.getBoundingClientRect();
    if (rect.width === 0 || rect.height === 0) return;

    const px = Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width));
    const py = Math.max(0, Math.min(1, (e.clientY - rect.top) / rect.height));
    const ry = (px - 0.5) * 14; // inclinaison horizontale douce
    const rx = (0.5 - py) * 12; // inclinaison verticale douce
    setTilt({
      rx,
      ry,
      gx: px * 100,
      gy: py * 100,
      active: true,
    });
  };

  const handlePointerReset = () => {
    setTilt({ rx: 0, ry: 0, gx: 50, gy: 35, active: false });
  };

  // Teinte du halo adaptée au rôle de chaque offre
  const haloClass = plan.recommended
    ? 'from-[#3FE0A3]/45 via-[#22B881]/25 to-[#0E241C]/40'
    : plan.id === 'free'
      ? 'from-[#3FE0A3]/22 via-white/10 to-transparent'
      : 'from-white/18 via-[#6F8279]/18 to-transparent';

  return (
    <div
      className="relative group h-full"
      style={{ perspective: '1150px' }}
      onPointerMove={handlePointerMove}
      onPointerDown={handlePointerMove}
      onPointerLeave={handlePointerReset}
      onPointerCancel={handlePointerReset}
    >
      {/* Halo lumineux derrière la carte 3D */}
      <div
        aria-hidden="true"
        className={`pointer-events-none absolute -inset-1.5 rounded-[22px] bg-gradient-to-br ${haloClass} blur-2xl transition-all duration-500 ${
          tilt.active
            ? 'opacity-100 scale-[1.03]'
            : plan.recommended
              ? 'opacity-70 scale-100'
              : 'opacity-40 group-hover:opacity-80'
        }`}
      />

      {/* Corps 3D inclinable */}
      <div
        ref={cardRef}
        className={`relative h-full rounded-2xl border p-7 sm:p-8 flex flex-col justify-between overflow-hidden will-change-transform ${
          plan.recommended
            ? 'border-[#3FE0A3]/50 bg-[#101714]'
            : 'border-white/12 bg-[#0D110F]'
        }`}
        style={{
          transform: `rotateX(${tilt.rx}deg) rotateY(${tilt.ry}deg) translateZ(${
            tilt.active ? '12px' : '0px'
          })`,
          transformStyle: 'preserve-3d',
          transition: tilt.active
            ? 'transform 90ms linear, border-color 220ms ease'
            : 'transform 520ms cubic-bezier(0.16, 1, 0.3, 1), border-color 220ms ease',
        }}
      >
        {/* Reflet spéculaire qui suit le curseur ou le doigt */}
        <div
          aria-hidden="true"
          className="pointer-events-none absolute inset-0 transition-opacity duration-300"
          style={{
            opacity: tilt.active ? 1 : 0,
            background: `radial-gradient(360px circle at ${tilt.gx}% ${tilt.gy}%, rgba(63, 224, 163, ${
              plan.recommended ? '0.16' : '0.10'
            }), transparent 62%)`,
          }}
        />

        {/* Contenu en léger relief Z */}
        <div
          className="relative z-10"
          style={{ transform: 'translateZ(20px)' }}
        >
          <div className="flex items-baseline justify-between gap-3">
            <h3 className="font-display text-2xl font-semibold text-[#F4F5F2]">
              {plan.name}
            </h3>
            <span
              className={`text-xs font-medium whitespace-nowrap ${
                plan.id === 'free'
                  ? 'text-[#3FE0A3]'
                  : plan.id === 'pro'
                    ? 'text-[#E6EAE7]'
                    : 'text-[#8F9A94]'
              }`}
            >
              {plan.statusLabel}
            </span>
          </div>

          <p className="mt-3 text-sm leading-relaxed text-[#A3AEA8]">
            {plan.tagline}
          </p>

          <div className="mt-7 pb-6 border-b border-white/8">
            <p className="font-mono text-3xl sm:text-4xl font-semibold text-[#F4F5F2] tabular-nums">
              {plan.priceDisplay.monthly}
            </p>
            {plan.priceDisplay.annual ? (
              <p className="mt-2 font-mono text-xs text-[#C7D0CB] tabular-nums">
                ou {plan.priceDisplay.annual}
              </p>
            ) : null}
            {plan.priceDisplay.launchHypothesis ? (
              <p className="mt-2 text-xs leading-relaxed text-[#3FE0A3]">
                {plan.priceDisplay.launchHypothesis}
              </p>
            ) : null}
            <p className="mt-2 text-[11px] text-[#7F8A84]">
              {plan.priceDisplay.periodNote}
            </p>
          </div>

          <ul className="mt-6 space-y-3.5">
            {plan.features.map((feat) => (
              <li key={feat.label} className="flex items-start gap-3">
                {feat.availability === 'available' ? (
                  <Check className="h-4 w-4 text-[#3FE0A3] shrink-0 mt-0.5" />
                ) : (
                  <Clock className="h-4 w-4 text-[#8F9A94] shrink-0 mt-0.5" />
                )}
                <div>
                  <p className="text-sm text-[#E4E8E5]">{feat.label}</p>
                  {feat.detail ? (
                    <p className="text-xs text-[#8F9A94] mt-0.5">
                      {feat.detail}
                    </p>
                  ) : null}
                </div>
              </li>
            ))}
          </ul>
        </div>

        <div
          className="relative z-10 mt-8 pt-6 border-t border-white/8"
          style={{ transform: 'translateZ(26px)' }}
        >
          <p className="text-[11px] leading-relaxed text-[#7F8A84] mb-4">
            {plan.summaryNote}
          </p>
          <button
            type="button"
            onClick={() => onAction(plan.ctaAction)}
            className={`flex h-11 w-full items-center justify-center gap-2 rounded-lg text-sm font-semibold transition-colors whitespace-nowrap ${
              plan.recommended
                ? 'bg-[#3FE0A3] text-[#070908] hover:bg-[#62E8B5]'
                : 'border border-white/15 bg-[#151B18] text-[#F4F5F2] hover:border-white/35'
            }`}
          >
            <span>{plan.ctaLabel}</span>
            <ArrowRight className="h-4 w-4" />
          </button>
        </div>
      </div>
    </div>
  );
}
