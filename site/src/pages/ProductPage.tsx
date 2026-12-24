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
        title="Comment ça marche."
        subtitle="Trouvez une voiture, calculez votre marge, vérifiez l’annonce, préparez votre message. Touchez chaque étape."
        image={ASSETS.demoHatch}
      />
      <ProductDemoSection />
      <DownloadBanner onOpenModal={onOpenModal} />
      <FinalCtaSection onOpenModal={onOpenModal} />
    </>
  );
}
