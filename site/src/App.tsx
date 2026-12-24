import { useState, useEffect, useCallback } from 'react';
import { X } from 'lucide-react';
import { Header, type AppRoute } from './components/navigation/Header';
import { HeroSection } from './components/hero/HeroSection';
import { MarketProblemSection } from './components/sections/MarketProblemSection';
import { DownloadBanner } from './components/sections/DownloadBanner';
import { HomeOverviewSection } from './components/sections/HomeOverviewSection';
import { FinalCtaSection } from './components/sections/FinalCtaSection';
import { Footer } from './components/sections/Footer';
import { MarketsPage } from './pages/MarketsPage';
import { ProductPage } from './pages/ProductPage';
import { AiPage } from './pages/AiPage';
import { PricingPage } from './pages/PricingPage';
import { FaqPage } from './pages/FaqPage';
import { LegalPages } from './pages/LegalPages';
import {
  EarlyAccessModal,
  type AccessModalMode,
} from './components/ui/EarlyAccessModal';
import { useSmoothScroll, scrollToTarget } from './hooks/useSmoothScroll';

const VALID_ROUTES: AppRoute[] = [
  '/',
  '/marches',
  '/produit',
  '/ia',
  '/tarifs',
  '/faq',
  '/contact',
  '/confidentialite',
  '/mentions-legales',
  '/conditions',
];

function resolveRouteFromLocation(): AppRoute {
  const path = window.location.pathname as AppRoute;
  return VALID_ROUTES.includes(path) ? path : '/';
}

export default function App() {
  const [route, setRoute] = useState<AppRoute>(() => resolveRouteFromLocation());
  const [modalState, setModalState] = useState<{
    open: boolean;
    mode: AccessModalMode;
  }>({ open: false, mode: 'discover' });
  const [privacyOpen, setPrivacyOpen] = useState(false);
  const [analyticsConsent, setAnalyticsConsent] = useState<boolean>(() => {
    try {
      return window.localStorage.getItem('af_consent_analytics') === 'true';
    } catch {
      return false;
    }
  });

  useSmoothScroll(route);

  useEffect(() => {
    const onPopState = () => {
      setRoute(resolveRouteFromLocation());
    };
    window.addEventListener('popstate', onPopState);
    return () => window.removeEventListener('popstate', onPopState);
  }, []);

  useEffect(() => {
    const titles: Record<AppRoute, string> = {
      '/': 'Flipus – Copilote intelligent d’achat-revente automobile',
      '/marches': 'Marchés européens & Import-Export – Flipus',
      '/produit': 'Produit & 7 modules interactifs – Flipus',
      '/ia': 'Intelligence artificielle Gemini – Flipus',
      '/tarifs': 'Tarifs – Flipus',
      '/faq': 'Profils & FAQ – Flipus',
      '/contact': 'Contact – Flipus',
      '/confidentialite': 'Politique de confidentialité – Flipus',
      '/mentions-legales': 'Mentions légales – Flipus',
      '/conditions': 'Conditions d’utilisation – Flipus',
    };
    document.title = titles[route];
  }, [route]);

  const handleNavigate = useCallback(
    (nextRoute: AppRoute, sectionId?: string) => {
      if (nextRoute !== route) {
        try {
          window.history.pushState({}, '', nextRoute);
        } catch {
          // Ignore dans les environnements sandboxés
        }
        setRoute(nextRoute);
        if (sectionId) {
          window.setTimeout(() => scrollToTarget(sectionId), 140);
        } else {
          window.scrollTo({ top: 0, behavior: 'auto' });
        }
      } else if (sectionId) {
        scrollToTarget(sectionId);
      } else {
        window.scrollTo({ top: 0, behavior: 'smooth' });
      }
    },
    [route]
  );

  const openModal = useCallback((mode: AccessModalMode) => {
    setModalState({ open: true, mode });
  }, []);

  const closeModal = useCallback(() => {
    setModalState((prev) => ({ ...prev, open: false }));
  }, []);

  const savePrivacyChoice = (allowOptional: boolean) => {
    setAnalyticsConsent(allowOptional);
    try {
      window.localStorage.setItem(
        'af_consent_analytics',
        allowOptional ? 'true' : 'false'
      );
    } catch {
      // ignore storage errors
    }
    setPrivacyOpen(false);
  };

  return (
    <div className="min-h-screen bg-[#070908] text-[#F4F5F2]">
      <Header
        currentRoute={route}
        onNavigate={handleNavigate}
        onOpenModal={openModal}
      />

      <main>
        {route === '/' ? (
          <>
            <HeroSection
              onOpenModal={openModal}
              onExploreProduct={() => handleNavigate('/produit')}
            />
            <MarketProblemSection />
            <DownloadBanner
              onOpenModal={openModal}
              onNavigate={handleNavigate}
            />
            <HomeOverviewSection onNavigate={handleNavigate} />
            <FinalCtaSection onOpenModal={openModal} />
          </>
        ) : route === '/marches' ? (
          <MarketsPage onNavigate={handleNavigate} onOpenModal={openModal} />
        ) : route === '/produit' ? (
          <ProductPage onNavigate={handleNavigate} onOpenModal={openModal} />
        ) : route === '/ia' ? (
          <AiPage onNavigate={handleNavigate} onOpenModal={openModal} />
        ) : route === '/tarifs' ? (
          <PricingPage onNavigate={handleNavigate} onOpenModal={openModal} />
        ) : route === '/faq' ? (
          <FaqPage onNavigate={handleNavigate} onOpenModal={openModal} />
        ) : (
          <LegalPages route={route} onNavigate={handleNavigate} />
        )}
      </main>

      <Footer
        onNavigate={handleNavigate}
        onOpenPrivacySettings={() => setPrivacyOpen(true)}
      />

      <EarlyAccessModal
        isOpen={modalState.open}
        mode={modalState.mode}
        onClose={closeModal}
      />

      {privacyOpen ? (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/80"
          role="dialog"
          aria-modal="true"
          aria-labelledby="af-privacy-title"
          onClick={(e) => {
            if (e.target === e.currentTarget) setPrivacyOpen(false);
          }}
        >
          <div className="relative w-full max-w-md rounded-2xl border border-white/12 bg-[#111613] p-6 sm:p-7">
            <button
              type="button"
              onClick={() => setPrivacyOpen(false)}
              aria-label="Fermer"
              className="absolute right-4 top-4 inline-flex h-9 w-9 items-center justify-center rounded-lg text-[#9AA59F] hover:text-[#F4F5F2]"
            >
              <X className="h-4 w-4" />
            </button>
            <h2
              id="af-privacy-title"
              className="font-display text-xl font-semibold text-[#F4F5F2]"
            >
              Préférences de confidentialité
            </h2>
            <p className="mt-2.5 text-sm leading-relaxed text-[#A8B3AD]">
              Ce site n’utilise aucun cookie publicitaire ni outil de mesure
              tiers actif actuellement. Vous pouvez enregistrer votre préférence
              pour d’éventuelles statistiques anonymisées futures.
            </p>
            <div className="mt-5 rounded-xl border border-white/8 bg-[#0B0F0D] p-4 flex items-center justify-between gap-4">
              <div>
                <p className="text-sm font-medium text-[#F4F5F2]">
                  Mesure d’audience optionnelle
                </p>
                <p className="text-xs text-[#7F8A84]">
                  Actuellement : {analyticsConsent ? 'Autorisée (inactive)' : 'Refusée'}
                </p>
              </div>
            </div>
            <div className="mt-6 flex flex-col sm:flex-row gap-3">
              <button
                type="button"
                onClick={() => savePrivacyChoice(false)}
                className="flex-1 h-10 rounded-lg border border-white/15 bg-[#151B18] text-xs font-medium text-[#F4F5F2] hover:border-white/35 transition-colors"
              >
                Refuser tout optionnel
              </button>
              <button
                type="button"
                onClick={() => savePrivacyChoice(true)}
                className="flex-1 h-10 rounded-lg bg-[#3FE0A3] text-xs font-semibold text-[#070908] hover:bg-[#62E8B5] transition-colors"
              >
                Enregistrer mon choix
              </button>
            </div>
          </div>
        </div>
      ) : null}
    </div>
  );
}
