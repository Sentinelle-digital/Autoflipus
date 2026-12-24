import { PricingSection } from '../components/pricing/PricingSection';
import { FinalCtaSection } from '../components/sections/FinalCtaSection';
import {
  PageHeaderBlock,
  PageStepFooter,
} from '../components/navigation/PageHierarchyNav';
import type { AccessModalMode } from '../components/ui/EarlyAccessModal';
import type { AppRoute } from '../components/navigation/Header';

interface PricingPageProps {
  onNavigate: (route: AppRoute, sectionId?: string) => void;
  onOpenModal: (mode: AccessModalMode) => void;
}

export function PricingPage({ onNavigate, onOpenModal }: PricingPageProps) {
  return (
    <div className="bg-[#070908] min-h-screen">
      <PageHeaderBlock
        currentRoute="/tarifs"
        kicker="Tarification transparente"
        title="Tarifs Flipus."
        subtitle="Trois cartes 3D interactives reflétant l’état exact de chaque offre — Gratuit validé, Pro en cours de validation et Business à venir — avec comparatif complet."
        onNavigate={onNavigate}
      />
      <PricingSection onOpenModal={onOpenModal} />
      <PageStepFooter currentRoute="/tarifs" onNavigate={onNavigate} />
      <FinalCtaSection onOpenModal={onOpenModal} />
    </div>
  );
}
