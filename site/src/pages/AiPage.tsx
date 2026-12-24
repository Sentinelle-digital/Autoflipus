import { ASSETS } from '../data/assets';
import { IntelligenceSection } from '../components/sections/IntelligenceSection';
import { FinalCtaSection } from '../components/sections/FinalCtaSection';
import { PageHeaderBlock } from '../components/navigation/PageHierarchyNav';
import type { AccessModalMode } from '../components/ui/EarlyAccessModal';

export function AiPage({ onOpenModal }: { onOpenModal: (mode: AccessModalMode) => void }) {
  return (
    <>
      <PageHeaderBlock
        title="Collez l’annonce. L’IA fait le tri."
        subtitle="Elle lit, elle résume, elle prépare votre message. Et c’est toujours vous qui décidez."
        image={ASSETS.demoTouring}
      />
      <IntelligenceSection />
      <FinalCtaSection onOpenModal={onOpenModal} />
    </>
  );
}
