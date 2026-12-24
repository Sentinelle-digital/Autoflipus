import { ProductDemoSection } from '../components/sections/ProductDemoSection';
import { DownloadBanner } from '../components/sections/DownloadBanner';
import { FinalCtaSection } from '../components/sections/FinalCtaSection';
import {
  PageHeaderBlock,
  PageStepFooter,
} from '../components/navigation/PageHierarchyNav';
import type { AppRoute } from '../components/navigation/Header';
import type { AccessModalMode } from '../components/ui/EarlyAccessModal';

interface ProductPageProps {
  onNavigate: (route: AppRoute) => void;
  onOpenModal: (mode: AccessModalMode) => void;
}

export function ProductPage({ onNavigate, onOpenModal }: ProductPageProps) {
  return (
    <div className="bg-[#070908] min-h-screen">
      <PageHeaderBlock
        currentRoute="/produit"
        kicker="Le cœur de Flipus"
        title="Sept modules réunis dans un seul copilote."
        subtitle="Parcourez les écrans interactifs fidèles à l’application Android native (Kotlin, Jetpack Compose) : sourcing, rentabilité, radar anti-arnaque, négociation FR/NL, importation, stock CRM et veille."
        onNavigate={onNavigate}
      />
      <ProductDemoSection />
      <DownloadBanner onOpenModal={onOpenModal} />
      <PageStepFooter currentRoute="/produit" onNavigate={onNavigate} />
      <FinalCtaSection onOpenModal={onOpenModal} />
    </div>
  );
}
