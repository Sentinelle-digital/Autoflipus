import { LANG, localPath, t, type Lang } from '../../lib/i18n';
import { useState, useEffect } from 'react';
import { Menu, X } from 'lucide-react';
import { ANDROID_OPEN } from '../../data/android';
import type { AccessModalMode } from '../ui/EarlyAccessModal';

export type AppRoute =
  | '/'
  | '/marches'
  | '/produit'
  | '/tarifs'
  | '/faq'
  | '/contact'
  | '/confidentialite'
  | '/mentions-legales'
  | '/conditions'
  | '/telecharger';

interface HeaderProps {
  currentRoute: AppRoute;
  onNavigate: (route: AppRoute, sectionId?: string) => void;
  onOpenModal: (mode: AccessModalMode) => void;
}

const NAV_ITEMS: { label: string; route: AppRoute }[] = [
  { label: t('Comment ça marche'), route: '/produit' },
  { label: t('Pays et import'), route: '/marches' },
  { label: t('Tarifs'), route: '/tarifs' },
  { label: t('Questions'), route: '/faq' },
];

const LANGUAGES: { lang: Lang; short: string; name: string }[] = [
  { lang: 'fr', short: 'FR', name: 'Français' },
  { lang: 'nl', short: 'NL', name: 'Nederlands' },
];

/** Lien vers la même page dans l’autre langue. */
function LanguageSwitch({ route, className = '' }: { route: AppRoute; className?: string }) {
  return (
    <div className={`flex items-center gap-1 text-base font-bold ${className}`}>
      {LANGUAGES.map(({ lang, short, name }) => (
        <a
          key={lang}
          href={localPath(route, lang)}
          hrefLang={lang}
          lang={lang}
          aria-label={name}
          aria-current={lang === LANG ? 'true' : undefined}
          className={`inline-flex h-11 min-w-10 items-center justify-center rounded-full px-2 transition-colors ${
            lang === LANG ? 'text-[#3FE0A3]' : 'text-white/75 hover:text-white'
          }`}
        >
          {short}
        </a>
      ))}
    </div>
  );
}

export function Header({ currentRoute, onNavigate, onOpenModal }: HeaderProps) {
  const [scrolled, setScrolled] = useState(false);
  const [mobileOpen, setMobileOpen] = useState(false);

  useEffect(() => {
    const onScroll = () => setScrolled(window.scrollY > 36);
    onScroll();
    window.addEventListener('scroll', onScroll, { passive: true });
    return () => window.removeEventListener('scroll', onScroll);
  }, []);

  useEffect(() => {
    if (!mobileOpen) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setMobileOpen(false);
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [mobileOpen]);

  const handleLinkClick = (
    e: React.MouseEvent<HTMLAnchorElement>,
    route: AppRoute
  ) => {
    e.preventDefault();
    setMobileOpen(false);
    onNavigate(route);
  };

  return (
    <header
      className={`fixed top-0 left-0 right-0 z-40 transition-all duration-300 ${
        scrolled || mobileOpen
          ? 'bg-[#070908]/95 py-3'
          : 'bg-transparent py-5'
      }`}
    >
      <div className="mx-auto flex max-w-[1380px] items-center justify-between gap-8 px-5 sm:px-8 lg:px-10">
        <a
          href={localPath('/')}
          onClick={(e) => handleLinkClick(e, '/')}
          className="shrink-0"
        >
          <img src="/logo-flipus.webp" alt="Flipus" width={400} height={194} className="h-12 w-auto sm:h-14" />
        </a>

        <nav
          aria-label={t('Navigation principale')}
          className="hidden lg:flex items-center gap-8"
        >
          {NAV_ITEMS.map((item) => {
            const isActive = currentRoute === item.route;
            return (
              <a
                key={item.route}
                href={localPath(item.route)}
                aria-current={isActive ? 'page' : undefined}
                onClick={(e) => handleLinkClick(e, item.route)}
                className={`relative text-base font-semibold whitespace-nowrap shrink-0 transition-colors pb-1 border-b-2 ${
                  isActive
                    ? 'text-[#3FE0A3] border-[#3FE0A3]'
                    : 'text-white border-transparent hover:border-white/40'
                }`}
              >
                {item.label}
              </a>
            );
          })}
        </nav>

        <div className="flex items-center gap-2 sm:gap-3 shrink-0">
          <LanguageSwitch route={currentRoute} />
          <button
            type="button"
            onClick={() => onOpenModal('discover')}
            className="hidden sm:inline-flex h-12 items-center justify-center rounded-full bg-[#3FE0A3] px-6 text-base font-bold text-[#070908] hover:bg-[#62E8B5] transition-colors whitespace-nowrap shrink-0"
          >
            {ANDROID_OPEN ? t('Télécharger') : t('Application')}
          </button>

          <button
            type="button"
            onClick={() => setMobileOpen((prev) => !prev)}
            aria-expanded={mobileOpen}
            aria-controls="af-mobile-nav"
            aria-label={mobileOpen ? t('Fermer le menu') : t('Ouvrir le menu')}
            className="lg:hidden inline-flex h-11 w-11 items-center justify-center rounded-full bg-white/12 text-white hover:bg-white/20 transition-colors"
          >
            {mobileOpen ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
          </button>
        </div>
      </div>

      {/* Menu mobile accessible */}
      {mobileOpen ? (
        <div
          id="af-mobile-nav"
          className="lg:hidden h-[calc(100dvh-4.5rem)] overflow-y-auto bg-[#070908] px-5 pb-8 pt-4"
        >
          <nav aria-label={t('Navigation mobile')} className="flex flex-col">
            {NAV_ITEMS.map((item) => {
              const isActive = currentRoute === item.route;
              return (
                <a
                  key={item.route}
                  href={localPath(item.route)}
                  onClick={(e) => handleLinkClick(e, item.route)}
                  className={`flex min-h-[60px] items-center font-display text-2xl font-bold transition-colors ${
                    isActive ? 'text-[#3FE0A3]' : 'text-[#F4F5F2] hover:text-[#3FE0A3]'
                  }`}
                >
                  {item.label}
                </a>
              );
            })}
          </nav>
          <button
            type="button"
            onClick={() => {
              setMobileOpen(false);
              onOpenModal('discover');
            }}
            className="btn-main mt-5 w-full"
          >
            {ANDROID_OPEN ? t('Télécharger') : t('Application')}
          </button>
        </div>
      ) : null}
    </header>
  );
}
