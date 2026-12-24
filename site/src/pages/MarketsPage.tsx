import { EuropeanMarketsSection } from '../components/sections/EuropeanMarketsSection';
import { ImportExportSection } from '../components/sections/ImportExportSection';
import { FinalCtaSection } from '../components/sections/FinalCtaSection';
import {
  PageHeaderBlock,
  PageStepFooter,
} from '../components/navigation/PageHierarchyNav';
import type { AppRoute } from '../components/navigation/Header';
import type { AccessModalMode } from '../components/ui/EarlyAccessModal';

interface MarketsPageProps {
  onNavigate: (route: AppRoute) => void;
  onOpenModal: (mode: AccessModalMode) => void;
}

export function MarketsPage({ onNavigate, onOpenModal }: MarketsPageProps) {
  return (
    <div className="bg-[#070908] min-h-screen">
      <PageHeaderBlock
        currentRoute="/marches"
        kicker="Sourcing & négoce transfrontalier"
        title="Six marchés européens et guide d’import-export."
        subtitle="Explorez les spécificités administratives, fiscales et logistiques des corridors BE, NL, LU, FR, DE et ES avant d’engager vos achats."
        onNavigate={onNavigate}
      />
      <EuropeanMarketsSection />
      <ImportExportSection />
      <PageStepFooter currentRoute="/marches" onNavigate={onNavigate} />
      <FinalCtaSection onOpenModal={onOpenModal} />
    </div>
  );
}
