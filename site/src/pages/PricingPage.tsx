import { ASSETS } from '../data/assets';
import { PricingSection } from '../components/pricing/PricingSection';
import { FinalCtaSection } from '../components/sections/FinalCtaSection';
import { PageHeaderBlock } from '../components/navigation/PageHierarchyNav';
import type { AccessModalMode } from '../components/ui/EarlyAccessModal';

export function PricingPage({ onOpenModal }: { onOpenModal: (mode: AccessModalMode) => void }) {
  return (
    <>
      <PageHeaderBlock
        title="Gratuit pour démarrer. Pro pour foncer."
        subtitle="Passez à Pro quand vos affaires décollent."
        image={ASSETS.heroCoupe}
      />
      <PricingSection showComparison onOpenModal={onOpenModal} />
      <FinalCtaSection onOpenModal={onOpenModal} />
    </>
  );
}
