import { ArrowRight } from 'lucide-react';
import { SamsungS26Mockup3D } from '../three/SamsungS26Mockup3D';
import type { AccessModalMode } from '../ui/EarlyAccessModal';

export function DownloadBanner({ onOpenModal }: { onOpenModal: (mode: AccessModalMode) => void }) {
  return (
    <section className="relative overflow-hidden bg-[#0C1713] py-20 sm:py-28">
      <div className="mx-auto grid max-w-[1380px] items-center gap-10 px-5 sm:px-8 lg:grid-cols-2 lg:gap-14 lg:px-10">
        <div className="reveal">
          <h2 className="font-display text-[clamp(2.2rem,4.8vw,4.2rem)] font-bold leading-[1.02] tracking-[-0.04em] text-white">
            Devant la voiture, tout est dans votre poche.
          </h2>
          <p className="mt-6 max-w-lg text-lg leading-relaxed text-[#C2CBC6]">
            Vérifiez les papiers, recalculez la marge et envoyez votre offre
            sans quitter le parking du vendeur.
          </p>
          <button type="button" onClick={() => onOpenModal('discover')} className="btn-main mt-9">
            <span>Bientôt sur Android</span>
            <ArrowRight className="h-5 w-5" />
          </button>
        </div>
        <SamsungS26Mockup3D />
      </div>
    </section>
  );
}
