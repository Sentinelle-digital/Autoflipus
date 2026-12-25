import { t } from '../../lib/i18n';
import { useState } from 'react';
import { DEMO_LISTINGS, type DemoListing } from '../../data/features';
import { TextTabs } from '../ui/TextTabs';
import { DemoSourcingTab } from './demo/DemoSourcingTab';
import { DemoProfitabilityTab } from './demo/DemoProfitabilityTab';
import { DemoRadarTab } from './demo/DemoRadarTab';
import { DemoNegotiationTab } from './demo/DemoNegotiationTab';
import { DemoImportTab } from './demo/DemoImportTab';
import { DemoStockTab } from './demo/DemoStockTab';
import { DemoAlertsTab } from './demo/DemoAlertsTab';

type DemoTabKey =
  | 'sourcing'
  | 'profitability'
  | 'radar'
  | 'negotiation'
  | 'import'
  | 'stock'
  | 'alerts';

const DEMO_TABS: { key: DemoTabKey; label: string }[] = [
  { key: 'sourcing', label: t('Rechercher') },
  { key: 'profitability', label: t('Calculer') },
  { key: 'radar', label: t('Vérifier') },
  { key: 'negotiation', label: t('Négocier') },
  { key: 'import', label: t('Importer') },
  { key: 'stock', label: t('Gérer le stock') },
  { key: 'alerts', label: t('Surveiller') },
];

export function ProductDemoSection() {
  const [activeTab, setActiveTab] = useState<DemoTabKey>('sourcing');
  const [selectedListing, setSelectedListing] = useState<DemoListing>(
    DEMO_LISTINGS[0]
  );

  const handleSelectListing = (
    listing: DemoListing,
    goToProfitability = false
  ) => {
    setSelectedListing(listing);
    if (goToProfitability) {
      setActiveTab('profitability');
    }
  };

  return (
    <section
      id="produit"
      className="relative bg-[#070908] pb-20 pt-6 sm:pb-28"
    >
      <div className="mx-auto max-w-[1380px] px-5 sm:px-8 lg:px-10">
        <div>
          <TextTabs label={t('Les fonctions de Flipus')} tabs={DEMO_TABS} active={activeTab} onChange={setActiveTab} />

          <div className="pt-10">
            {activeTab === 'sourcing' ? (
              <DemoSourcingTab
                selectedListingId={selectedListing.id}
                onSelectListing={handleSelectListing}
              />
            ) : null}
            {activeTab === 'profitability' ? (
              <DemoProfitabilityTab listing={selectedListing} />
            ) : null}
            {activeTab === 'radar' ? (
              <DemoRadarTab listing={selectedListing} />
            ) : null}
            {activeTab === 'negotiation' ? <DemoNegotiationTab /> : null}
            {activeTab === 'import' ? <DemoImportTab /> : null}
            {activeTab === 'stock' ? <DemoStockTab /> : null}
            {activeTab === 'alerts' ? <DemoAlertsTab /> : null}
          </div>

        </div>
      </div>
    </section>
  );
}
