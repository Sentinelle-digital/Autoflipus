import { ASSETS } from '../data/assets';
import { ProductDemoSection } from '../components/sections/ProductDemoSection';
import { DownloadBanner } from '../components/sections/DownloadBanner';
import { FinalCtaSection } from '../components/sections/FinalCtaSection';
import { PageHeaderBlock } from '../components/navigation/PageHierarchyNav';
import type { AccessModalMode } from '../components/ui/EarlyAccessModal';

export function ProductPage({ onOpenModal }: { onOpenModal: (mode: AccessModalMode) => void }) {
  return (
    <>
      <PageHeaderBlock
        title="Essayez Flipus, là, maintenant."
        subtitle="Choisissez une voiture, jouez avec le prix, préparez votre message. Les annonces sont des exemples."
        image={ASSETS.demoHatch}
      />
      <ProductDemoSection />
      <DownloadBanner onOpenModal={onOpenModal} />
      <FinalCtaSection onOpenModal={onOpenModal} />
    </>
  );
}
