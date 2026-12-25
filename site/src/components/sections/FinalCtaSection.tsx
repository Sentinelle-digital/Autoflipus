import { t } from '../../lib/i18n';
import { ArrowRight } from 'lucide-react';
import { ANDROID_CTA } from '../../data/android';
import { ASSETS } from '../../data/assets';
import { SafeImage } from '../ui/SafeImage';
import type { AccessModalMode } from '../ui/EarlyAccessModal';

export function FinalCtaSection({ onOpenModal }: { onOpenModal: (mode: AccessModalMode) => void }) {
  return (
    <section className="relative flex min-h-[560px] items-start justify-center overflow-hidden bg-[#070908] sm:min-h-[680px]">
      <SafeImage
        src={ASSETS.ctaHorizon}
        alt={t('Coupé noir sous une ligne de lumière')}
        className="absolute inset-0 h-full w-full object-cover object-center"
      />
      <div
        aria-hidden="true"
        className="absolute inset-0 bg-[linear-gradient(180deg,#070908_0%,rgba(7,9,8,0.55)_32%,rgba(7,9,8,0)_55%,#070908_100%)]"
      />
      <div className="relative z-10 mx-auto max-w-3xl px-5 pt-12 text-center sm:px-8 sm:pt-14">
        <h2 className="font-display text-[clamp(2rem,3.7vw,3.35rem)] font-semibold leading-[1.02] tracking-[-0.04em] text-white">{t('Votre prochaine affaire commence ici.')}</h2>
        <button type="button" onClick={() => onOpenModal('discover')} className="btn-main mt-8">
          <span>{ANDROID_CTA}</span>
          <ArrowRight className="h-5 w-5" />
        </button>
      </div>
    </section>
  );
}
