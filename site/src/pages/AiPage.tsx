import { IntelligenceSection } from '../components/sections/IntelligenceSection';
import { FinalCtaSection } from '../components/sections/FinalCtaSection';
import {
  PageHeaderBlock,
  PageStepFooter,
} from '../components/navigation/PageHierarchyNav';
import type { AppRoute } from '../components/navigation/Header';
import type { AccessModalMode } from '../components/ui/EarlyAccessModal';

interface AiPageProps {
  onNavigate: (route: AppRoute) => void;
  onOpenModal: (mode: AccessModalMode) => void;
}

export function AiPage({ onNavigate, onOpenModal }: AiPageProps) {
  return (
    <div className="bg-[#070908] min-h-screen">
      <PageHeaderBlock
        currentRoute="/ia"
        kicker="Firebase AI / Gemini"
        title="L’intelligence artificielle au service de votre jugement."
        subtitle="Extraction d’informations d’annonces, aide à l’analyse, préparation des recherches et rédaction de messages de négociation FR/NL — sans jamais décider à votre place."
        onNavigate={onNavigate}
      />
      <IntelligenceSection />
      <PageStepFooter currentRoute="/ia" onNavigate={onNavigate} />
      <FinalCtaSection onOpenModal={onOpenModal} />
    </div>
  );
}
