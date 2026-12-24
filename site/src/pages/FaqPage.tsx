import { t } from '../lib/i18n';
import { ASSETS } from '../data/assets';
import { AudienceSection } from '../components/sections/AudienceSection';
import { FaqSection } from '../components/sections/FaqSection';
import { FinalCtaSection } from '../components/sections/FinalCtaSection';
import { PageHeaderBlock } from '../components/navigation/PageHierarchyNav';
import type { AccessModalMode } from '../components/ui/EarlyAccessModal';

export function FaqPage({ onOpenModal }: { onOpenModal: (mode: AccessModalMode) => void }) {
  return (
    <>
      <PageHeaderBlock
        title={t('Vos questions, nos réponses.')}
        subtitle={t('Pour les marchands, les importateurs et ceux qui se lancent.')}
        image={ASSETS.ctaHorizon}
      />
      <AudienceSection />
      <FaqSection />
      <FinalCtaSection onOpenModal={onOpenModal} />
    </>
  );
}
