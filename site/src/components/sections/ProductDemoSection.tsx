import { useState, useRef, useEffect } from 'react';
import gsap from 'gsap';
import { ScrollTrigger } from 'gsap/ScrollTrigger';
import { DEMO_LISTINGS, type DemoListing } from '../../data/features';
import { DemoSourcingTab } from './demo/DemoSourcingTab';
import { DemoProfitabilityTab } from './demo/DemoProfitabilityTab';
import { DemoRadarTab } from './demo/DemoRadarTab';
import { DemoNegotiationTab } from './demo/DemoNegotiationTab';
import { DemoImportTab } from './demo/DemoImportTab';
import { DemoStockTab } from './demo/DemoStockTab';
import { DemoAlertsTab } from './demo/DemoAlertsTab';

gsap.registerPlugin(ScrollTrigger);

type DemoTabKey =
  | 'sourcing'
  | 'profitability'
  | 'radar'
  | 'negotiation'
  | 'import'
  | 'stock'
  | 'alerts';

const DEMO_TABS: { key: DemoTabKey; index: string; label: string }[] = [
  { key: 'sourcing', index: 'A', label: 'Sourcing' },
  { key: 'profitability', index: 'B', label: 'Rentabilité' },
  { key: 'radar', index: 'C', label: 'Anti-arnaque' },
  { key: 'negotiation', index: 'D', label: 'Négociation' },
  { key: 'import', index: 'E', label: 'Importation' },
  { key: 'stock', index: 'F', label: 'Stock & CRM' },
  { key: 'alerts', index: 'G', label: 'Veille & alertes' },
];

export function ProductDemoSection() {
  const [activeTab, setActiveTab] = useState<DemoTabKey>('sourcing');
  const [selectedListing, setSelectedListing] = useState<DemoListing>(
    DEMO_LISTINGS[0]
  );
  const sectionRef = useRef<HTMLElement>(null);

  useEffect(() => {
    const prefersReduced = window.matchMedia(
      '(prefers-reduced-motion: reduce)'
    ).matches;
    if (prefersReduced || !sectionRef.current) return;

    const ctx = gsap.context(() => {
      gsap.from('.pd-reveal', {
        y: 24,
        opacity: 0,
        duration: 0.72,
        stagger: 0.08,
        ease: 'power2.out',
        clearProps: 'transform,opacity',
        scrollTrigger: {
          trigger: sectionRef.current,
          start: 'top 78%',
          once: true,
        },
      });
    }, sectionRef);

    return () => ctx.revert();
  }, []);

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
      ref={sectionRef}
      className="relative bg-[#070908] py-24 sm:py-32 hairline-t"
    >
      <div className="mx-auto max-w-[1380px] px-5 sm:px-8 lg:px-10">
        <div className="grid gap-8 lg:grid-cols-12 lg:items-end mb-12">
          <div className="lg:col-span-7">
            <p className="pd-reveal text-xs font-medium tracking-[0.06em] text-[#3FE0A3] mb-4">
              Le cœur du produit
            </p>
            <h2 className="pd-reveal font-display text-[clamp(1.9rem,3.4vw,3.1rem)] font-semibold leading-[1.1] text-[#F4F5F2]">
              Explorez chaque étape du flux Flipus en direct.
            </h2>
          </div>
          <div className="lg:col-span-5">
            <p className="pd-reveal text-base leading-relaxed text-[#B2BBB6]">
              Cette démonstration web illustre fidèlement les modules de
              l’application Android native. Toutes les annonces, marges et
              dossiers affichés sont explicitement fictifs.
            </p>
          </div>
        </div>

        {/* Navigation à 7 onglets scrollable proprement sur mobile */}
        <div className="pd-reveal rounded-2xl border border-white/10 bg-[#111613] overflow-hidden">
          <div
            role="tablist"
            aria-label="Modules de démonstration Flipus"
            className="flex overflow-x-auto border-b border-white/10 bg-[#0C0F0D] px-2 pt-2 gap-1"
          >
            {DEMO_TABS.map((tab) => {
              const isActive = tab.key === activeTab;
              return (
                <button
                  key={tab.key}
                  type="button"
                  role="tab"
                  aria-selected={isActive}
                  onClick={() => setActiveTab(tab.key)}
                  className={`inline-flex h-12 items-center gap-2 border-b-2 px-4 text-sm font-medium transition-colors whitespace-nowrap shrink-0 ${
                    isActive
                      ? 'border-[#3FE0A3] text-[#F4F5F2] bg-[#111613] rounded-t-lg'
                      : 'border-transparent text-[#8F9A94] hover:text-[#E6EAE7]'
                  }`}
                >
                  <span
                    className={`font-mono text-[11px] ${
                      isActive ? 'text-[#3FE0A3]' : 'text-[#66706B]'
                    }`}
                  >
                    {tab.index}.
                  </span>
                  <span>{tab.label}</span>
                </button>
              );
            })}
          </div>

          <div className="p-5 sm:p-8 lg:p-10">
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

          <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2 border-t border-white/8 bg-[#0C0F0D] px-6 py-3 text-[11px] text-[#7F8A84]">
            <span>
              Démonstration interactive · Données fictives à titre illustratif
            </span>
            <span>
              Architecture réelle : Android natif · Kotlin · Jetpack Compose · FastAPI · Firebase
            </span>
          </div>
        </div>
      </div>
    </section>
  );
}
