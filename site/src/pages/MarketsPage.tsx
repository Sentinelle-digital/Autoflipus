import { t } from '../lib/i18n';
import { ASSETS } from '../data/assets';
import { EuropeanMarketsSection } from '../components/sections/EuropeanMarketsSection';
import { ImportExportSection } from '../components/sections/ImportExportSection';
import { FinalCtaSection } from '../components/sections/FinalCtaSection';
import { PageHeaderBlock } from '../components/navigation/PageHierarchyNav';
import type { AccessModalMode } from '../components/ui/EarlyAccessModal';

export function MarketsPage({ onOpenModal }: { onOpenModal: (mode: AccessModalMode) => void }) {
  return (
    <>
      <PageHeaderBlock
        title={t('Pays par pays. Zéro mauvaise surprise.')}
        subtitle={t('Papiers, frais, délais : ce qu’il faut savoir avant d’acheter une voiture à l’étranger.')}
        image={ASSETS.demoSuv}
      />
      <EuropeanMarketsSection />
      <ImportExportSection />
      <FinalCtaSection onOpenModal={onOpenModal} />
    </>
  );
}
