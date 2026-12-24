import { AudienceSection } from '../components/sections/AudienceSection';
import { FaqSection } from '../components/sections/FaqSection';
import { FinalCtaSection } from '../components/sections/FinalCtaSection';
import {
  PageHeaderBlock,
  PageStepFooter,
} from '../components/navigation/PageHierarchyNav';
import type { AppRoute } from '../components/navigation/Header';
import type { AccessModalMode } from '../components/ui/EarlyAccessModal';

interface FaqPageProps {
  onNavigate: (route: AppRoute) => void;
  onOpenModal: (mode: AccessModalMode) => void;
}

export function FaqPage({ onNavigate, onOpenModal }: FaqPageProps) {
  return (
    <div className="bg-[#070908] min-h-screen">
      <PageHeaderBlock
        currentRoute="/faq"
        kicker="Accompagnement & profils"
        title="Profils concernés et questions fréquentes."
        subtitle="Découvrez à quels acteurs de l’achat-revente automobile s’adresse Flipus et consultez des réponses directes alignées sur l’état réel du produit."
        onNavigate={onNavigate}
      />
      <AudienceSection />
      <FaqSection />
      <PageStepFooter currentRoute="/faq" onNavigate={onNavigate} />
      <FinalCtaSection onOpenModal={onOpenModal} />
    </div>
  );
}
