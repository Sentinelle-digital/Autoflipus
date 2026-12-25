import { localPath, t } from '../../lib/i18n';
import { lazy, Suspense, useRef } from 'react';
import { ArrowRight, Download } from 'lucide-react';
import { ANDROID_CTA, ANDROID_OPEN, APK_FACTS, APK_URL, TRIAL_FACT } from '../../data/android';
import { useNearViewport } from '../../hooks/useNearViewport';
import type { AccessModalMode } from '../ui/EarlyAccessModal';

const SamsungS26Mockup3D = lazy(() =>
  import('../three/SamsungS26Mockup3D').then((m) => ({ default: m.SamsungS26Mockup3D }))
);

export function DownloadBanner({ onOpenModal }: { onOpenModal: (mode: AccessModalMode) => void }) {
  const phoneRef = useRef<HTMLDivElement>(null);
  const near = useNearViewport(phoneRef);

  return (
    <section id="android" className="relative overflow-hidden bg-[#0C1713] py-20 sm:py-28">
      <div className="mx-auto grid max-w-[1380px] items-center gap-10 px-5 sm:px-8 lg:grid-cols-2 lg:gap-14 lg:px-10">
        <div className="reveal">
          <h2 className="font-display text-[clamp(2.2rem,4.8vw,4.2rem)] font-bold leading-[1.02] tracking-[-0.04em] text-white">
            {ANDROID_OPEN
              ? t('L’application Android est là.')
              : t('Devant la voiture, tout est dans votre poche.')}
          </h2>
          <p className="mt-6 max-w-lg text-lg leading-relaxed text-[#C2CBC6]">{t('Vérifiez les papiers, recalculez la marge et envoyez votre offre sans quitter le parking du vendeur.')}</p>
          {ANDROID_OPEN ? (
            <>
              <div className="mt-9 flex flex-wrap gap-3">
                <a href={APK_URL} className="btn-main">
                  <Download className="h-5 w-5" />
                  <span>{ANDROID_CTA}</span>
                </a>
                <a href={localPath('/telecharger')} className="btn-ghost">{t('Comment l’installer')}</a>
              </div>
              <p className="mt-6 text-base font-semibold text-white">{TRIAL_FACT}</p>
              <p className="mt-1 text-base text-[#C2CBC6]">{APK_FACTS}</p>
            </>
          ) : (
            <button type="button" onClick={() => onOpenModal('discover')} className="btn-main mt-9">
              <span>{ANDROID_CTA}</span>
              <ArrowRight className="h-5 w-5" />
            </button>
          )}
        </div>
        <div ref={phoneRef} className="min-h-[570px] sm:min-h-[670px] lg:min-h-[740px]">
          {near ? (
            <Suspense fallback={null}>
              <SamsungS26Mockup3D />
            </Suspense>
          ) : null}
        </div>
      </div>
    </section>
  );
}
