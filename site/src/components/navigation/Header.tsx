import { LANG, localPath, t, type Lang } from '../../lib/i18n';
import { lazy, useEffect, useState } from 'react';
import { pauseSmoothScroll } from '../../hooks/useSmoothScroll';
import { setMenuOpen } from '../../lib/menu';
import { Lazy3D } from '../three/Lazy3D';
import { Burger3D } from './Burger3D';
import { ANDROID_OPEN } from '../../data/android';
import { WEB_APP_URL } from '../../data/webApp';
import type { AccessModalMode } from '../ui/EarlyAccessModal';

const FooterScene3D = lazy(() => import('../three/FooterScene3D'));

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

const MENU_ITEMS = [...NAV_ITEMS, { label: t('Contact'), route: '/contact' as AppRoute }];

const LANGUAGES: { lang: Lang; short: string; name: string }[] = [
  { lang: 'fr', short: 'FR', name: 'Français' },
  { lang: 'nl', short: 'NL', name: 'Nederlands' },
];

/** Lien vers la même page dans l’autre langue. */
function LanguageSwitch({ route, className = '' }: { route: AppRoute; className?: string }) {
  return (
    <div className={`flex items-center gap-1 text-base font-semibold ${className}`}>
      {LANGUAGES.map(({ lang, short, name }) => (
        <a
          key={lang}
          href={localPath(route, lang)}
          hrefLang={lang}
          lang={lang}
          aria-label={name}
          aria-current={lang === LANG ? 'true' : undefined}
          className={`inline-flex h-11 min-w-10 items-center justify-center rounded-[10px] px-2 transition-colors ${
            lang === LANG ? 'text-white' : 'text-white/55 hover:text-white'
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
  const [menuOpen, setOpen] = useState(false);
  const [scene, setScene] = useState(false);

  useEffect(() => {
    const onScroll = () => setScrolled(window.scrollY > 36);
    onScroll();
    window.addEventListener('scroll', onScroll, { passive: true });
    return () => window.removeEventListener('scroll', onScroll);
  }, []);

  useEffect(() => {
    if (!menuOpen) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setOpen(false);
    };
    window.addEventListener('keydown', onKey);
    // La page derrière le menu ne défile plus et n'est plus atteignable au clavier.
    const behind = document.querySelectorAll('main, footer');
    behind.forEach((el) => el.setAttribute('inert', ''));
    document.documentElement.style.overflow = 'hidden';
    setMenuOpen(true);
    const resumeScroll = pauseSmoothScroll();
    return () => {
      window.removeEventListener('keydown', onKey);
      behind.forEach((el) => el.removeAttribute('inert'));
      document.documentElement.style.overflow = '';
      setMenuOpen(false);
      resumeScroll();
      setScene(false);
    };
  }, [menuOpen]);

  const handleLinkClick = (
    e: React.MouseEvent<HTMLAnchorElement>,
    route: AppRoute
  ) => {
    e.preventDefault();
    setOpen(false);
    onNavigate(route);
  };

  return (
    <header
      className={`fixed top-0 left-0 right-0 z-40 transition-all duration-300 ${
        scrolled || menuOpen
          ? `py-3 ${menuOpen ? '' : 'bg-[#070908]/95'}`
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
                    ? 'text-white border-white'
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
          <a
            href={WEB_APP_URL}
            className="hidden h-12 items-center rounded-[10px] border border-white/25 px-5 text-base font-semibold whitespace-nowrap text-white transition-colors hover:border-white/60 xl:inline-flex"
          >
            {t('Se connecter')}
          </a>
          <button
            type="button"
            onClick={() => onOpenModal('discover')}
            className="hidden sm:inline-flex h-12 items-center justify-center rounded-[10px] bg-[#3FE0A3] px-6 text-base font-semibold text-[#070908] hover:bg-[#62E8B5] transition-colors whitespace-nowrap shrink-0"
          >
            {ANDROID_OPEN ? t('Télécharger') : t('Application')}
          </button>

          <button
            type="button"
            onClick={() => setOpen((prev) => !prev)}
            aria-expanded={menuOpen}
            aria-controls="af-mobile-nav"
            aria-label={menuOpen ? t('Fermer le menu') : t('Ouvrir le menu')}
            className="inline-flex h-12 w-12 items-center justify-center rounded-[10px] bg-white/12 text-white hover:bg-white/20 transition-colors"
          >
            <Burger3D open={menuOpen} />
          </button>
        </div>
      </div>

      {/* Menu plein écran, avec le nom et la voiture en 3D dans le bas */}
      {menuOpen ? (
        <div id="af-mobile-nav" className="fade-in fixed inset-0 -z-10 overflow-x-hidden overflow-y-auto bg-[#070908]">
          <div className="mx-auto flex min-h-full max-w-[1380px] flex-col px-5 pt-24 sm:px-8 lg:px-10 lg:pt-24">
            <nav aria-label={t('Navigation mobile')} className="menu-list flex flex-col items-start">
              {MENU_ITEMS.map((item, i) => {
                const isActive = currentRoute === item.route;
                return (
                  <a
                    key={item.route}
                    href={localPath(item.route)}
                    aria-current={isActive ? 'page' : undefined}
                    onClick={(e) => handleLinkClick(e, item.route)}
                    style={{ animationDelay: `${60 + i * 60}ms` }}
                    className={`menu-link flex min-h-[56px] items-center font-display text-3xl font-semibold sm:text-4xl lg:min-h-[60px] ${
                      isActive ? 'text-white' : 'text-[#B2BBB6] hover:text-white'
                    }`}
                  >
                    {item.label}
                  </a>
                );
              })}
            </nav>
            <div className="mt-6 flex flex-wrap gap-3">
              <button
                type="button"
                onClick={() => {
                  setOpen(false);
                  onOpenModal('discover');
                }}
                className="btn-main flex-1 sm:flex-none"
              >
                {ANDROID_OPEN ? t('Télécharger') : t('Application')}
              </button>
              <a href={WEB_APP_URL} className="btn-ghost flex-1 sm:flex-none">
                {t('Se connecter')}
              </a>
            </div>
            <div className="relative mx-[calc(50%-50vw)] mt-auto h-[200px] shrink-0 lg:h-[240px]">
              <Lazy3D
                className={`pointer-events-none absolute inset-0 transition-opacity duration-700 ${
                  scene ? 'opacity-100' : 'opacity-0'
                }`}
              >
                <FooterScene3D inMenu onReady={setScene} />
              </Lazy3D>
            </div>
          </div>
        </div>
      ) : null}
    </header>
  );
}
