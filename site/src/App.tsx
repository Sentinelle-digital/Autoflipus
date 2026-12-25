import { localPath, stripLang, t } from './lib/i18n';
import { useState, useEffect, useCallback } from 'react';
import { Header, type AppRoute } from './components/navigation/Header';
import { DownloadBanner } from './components/sections/DownloadBanner';
import { HomeHero } from './components/home/HomeHero';
import { HomeFile } from './components/home/HomeFile';
import { HomeWork } from './components/home/HomeWork';
import { HomeWeb } from './components/home/HomeWeb';
import { HomeSources } from './components/home/HomeSources';
import { HomeChecks } from './components/home/HomeChecks';
import { HomeRoutes } from './components/home/HomeRoutes';
import { HomeQuestions } from './components/home/HomeQuestions';
import { PricingSection } from './components/pricing/PricingSection';
import { useReveal } from './hooks/useReveal';
import { FinalCtaSection } from './components/sections/FinalCtaSection';
import { Footer } from './components/sections/Footer';
import { MarketsPage } from './pages/MarketsPage';
import { ProductPage } from './pages/ProductPage';
import { PricingPage } from './pages/PricingPage';
import { FaqPage } from './pages/FaqPage';
import { DownloadPage } from './pages/DownloadPage';
import { ANDROID_OPEN } from './data/android';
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
  '/tarifs',
  '/faq',
  '/contact',
  '/confidentialite',
  '/mentions-legales',
  '/conditions',
  ...(ANDROID_OPEN ? (['/telecharger'] as const) : []),
];

function resolveRouteFromLocation(): AppRoute {
  const path = stripLang(window.location.pathname) as AppRoute;
  return VALID_ROUTES.includes(path) ? path : '/';
}

export default function App() {
  const [route, setRoute] = useState<AppRoute>(() => resolveRouteFromLocation());
  const [modalState, setModalState] = useState<{
    open: boolean;
    mode: AccessModalMode;
  }>({ open: false, mode: 'discover' });

  useSmoothScroll(route);
  useReveal(route);

  useEffect(() => {
    const onPopState = () => {
      setRoute(resolveRouteFromLocation());
    };
    window.addEventListener('popstate', onPopState);
    return () => window.removeEventListener('popstate', onPopState);
  }, []);

  useEffect(() => {
    const titles: Record<AppRoute, string> = {
      '/': t('Flipus – Connaissez votre marge avant d’acheter'),
      '/marches': t('Pays et import – Flipus'),
      '/produit': t('Comment ça marche – Flipus'),
      '/tarifs': t('Tarifs – Flipus'),
      '/faq': t('Questions – Flipus'),
      '/contact': t('Contact – Flipus'),
      '/confidentialite': t('Confidentialité – Flipus'),
      '/mentions-legales': t('Mentions légales – Flipus'),
      '/conditions': t('Conditions d’utilisation – Flipus'),
      '/telecharger': t('Télécharger – Flipus'),
    };
    document.title = titles[route];
  }, [route]);

  const handleNavigate = useCallback(
    (nextRoute: AppRoute, sectionId?: string) => {
      if (nextRoute !== route) {
        try {
          window.history.pushState({}, '', localPath(nextRoute));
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

  const openModal = useCallback(
    (mode: AccessModalMode) => {
      if (ANDROID_OPEN && mode === 'discover') {
        handleNavigate('/telecharger');
        return;
      }
      setModalState({ open: true, mode });
    },
    [handleNavigate]
  );

  const closeModal = useCallback(() => {
    setModalState((prev) => ({ ...prev, open: false }));
  }, []);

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
            <HomeHero onNavigate={handleNavigate} />
            <HomeFile />
            <HomeWork />
            <HomeWeb />
            <HomeSources />
            <HomeChecks />
            <HomeRoutes onNavigate={handleNavigate} />
            <DownloadBanner onOpenModal={openModal} />
            <PricingSection title={t('Commencez gratuitement.')} onOpenModal={openModal} />
            <HomeQuestions onNavigate={handleNavigate} />
            <FinalCtaSection onOpenModal={openModal} />
          </>
        ) : route === '/marches' ? (
          <MarketsPage onOpenModal={openModal} />
        ) : route === '/produit' ? (
          <ProductPage onOpenModal={openModal} />
        ) : route === '/tarifs' ? (
          <PricingPage onOpenModal={openModal} />
        ) : route === '/faq' ? (
          <FaqPage onOpenModal={openModal} />
        ) : route === '/telecharger' ? (
          <DownloadPage />
        ) : (
          <LegalPages route={route} onNavigate={handleNavigate} />
        )}
      </main>

      <Footer onNavigate={handleNavigate} />

      <EarlyAccessModal
        isOpen={modalState.open}
        mode={modalState.mode}
        onClose={closeModal}
      />

    </div>
  );
}
