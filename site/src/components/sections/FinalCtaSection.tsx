import { ArrowRight } from 'lucide-react';
import { ASSETS } from '../../data/assets';
import { SafeImage } from '../ui/SafeImage';
import type { AccessModalMode } from '../ui/EarlyAccessModal';

interface FinalCtaSectionProps {
  onOpenModal: (mode: AccessModalMode) => void;
}

export function FinalCtaSection({ onOpenModal }: FinalCtaSectionProps) {
  return (
    <section className="relative overflow-hidden bg-[#070908] py-28 sm:py-36 hairline-t">
      <div className="absolute inset-0 z-0">
        <SafeImage
          src={ASSETS.ctaHorizon}
          alt="Silhouette de coupé sportif dans un studio sombre sous une ligne lumineuse horizontale"
          className="h-full w-full object-cover object-center opacity-75"
        />
        <div
          aria-hidden="true"
          className="absolute inset-0 bg-gradient-to-t from-[#070908] via-[#070908]/72 to-[#070908]/85"
        />
      </div>

      <div className="relative z-10 mx-auto max-w-3xl px-5 sm:px-8 text-center">
        <p className="text-xs font-medium tracking-[0.06em] text-[#3FE0A3] mb-5">
          Flipus
        </p>
        <h2 className="font-display text-[clamp(2.1rem,4.2vw,3.6rem)] font-semibold leading-[1.08] text-[#F4F5F2]">
          Votre prochaine opportunité commence ici.
        </h2>
        <p className="mt-5 text-base sm:text-lg leading-relaxed text-[#C2CBC6]">
          Donnez une nouvelle dimension à votre activité d’achat-revente
          automobile.
        </p>
        <div className="mt-9 flex flex-wrap items-center justify-center gap-4">
          <button
            type="button"
            onClick={() => onOpenModal('discover')}
            className="inline-flex h-12 items-center justify-center gap-2.5 rounded-lg bg-[#3FE0A3] px-7 text-sm font-semibold text-[#070908] hover:bg-[#62E8B5] transition-colors whitespace-nowrap"
          >
            <span>Découvrir Flipus</span>
            <ArrowRight className="h-4 w-4" />
          </button>
          <a
            href="https://github.com/Sentinelle-digital/Autoflipus"
            target="_blank"
            rel="noopener noreferrer"
            className="inline-flex h-12 items-center justify-center rounded-lg border border-white/18 bg-[#070908]/75 px-6 text-sm font-medium text-[#F4F5F2] hover:border-white/38 transition-colors whitespace-nowrap"
          >
            Dépôt GitHub officiel
          </a>
        </div>
      </div>
    </section>
  );
}
