import { useState, useEffect } from 'react';
import { Menu, X } from 'lucide-react';
import type { AccessModalMode } from '../ui/EarlyAccessModal';

export type AppRoute =
  | '/'
  | '/marches'
  | '/produit'
  | '/ia'
  | '/tarifs'
  | '/faq'
  | '/contact'
  | '/confidentialite'
  | '/mentions-legales'
  | '/conditions';

interface HeaderProps {
  currentRoute: AppRoute;
  onNavigate: (route: AppRoute, sectionId?: string) => void;
  onOpenModal: (mode: AccessModalMode) => void;
}

const NAV_ITEMS: { label: string; route: AppRoute }[] = [
  { label: 'Accueil', route: '/' },
  { label: 'Marchés', route: '/marches' },
  { label: 'Produit', route: '/produit' },
  { label: 'IA', route: '/ia' },
  { label: 'Tarifs', route: '/tarifs' },
  { label: 'FAQ', route: '/faq' },
];

export function Header({ currentRoute, onNavigate, onOpenModal }: HeaderProps) {
  const [scrolled, setScrolled] = useState(false);
  const [mobileOpen, setMobileOpen] = useState(false);
  const [shineX, setShineX] = useState(50);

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
      onPointerMove={(e) => {
        const rect = e.currentTarget.getBoundingClientRect();
        if (rect.width > 0) {
          setShineX(((e.clientX - rect.left) / rect.width) * 100);
        }
      }}
      className={`fixed top-0 left-0 right-0 z-40 transition-all duration-300 ${
        scrolled || mobileOpen
          ? 'bg-[#070908]/95 border-b border-white/12 py-3 shadow-[0_12px_36px_rgba(0,0,0,0.55)]'
          : 'bg-[#070908]/68 border-b border-white/8 py-4'
      }`}
    >
      {/* Reflet métallique 3D dynamique qui suit le curseur sur la tranche du header */}
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-x-0 bottom-0 h-[1px] transition-opacity duration-300"
        style={{
          background: `radial-gradient(240px circle at ${shineX}% 50%, rgba(63, 224, 163, 0.85), rgba(255,255,255,0.08) 55%, transparent 80%)`,
        }}
      />

      {/* Contrat Top Bar strict : 3 zones (Wordmark — onglets de pages — 1 action principale) */}
      <div className="mx-auto flex max-w-[1380px] items-center justify-between gap-8 px-5 sm:px-8 lg:px-10">
        <a
          href="/"
          onClick={(e) => handleLinkClick(e, '/')}
          className="shrink-0"
        >
          <img src="/logo-flipus.webp" alt="Flipus" width={400} height={194} className="h-10 sm:h-11 w-auto" />
        </a>

        <nav
          aria-label="Navigation principale"
          className="hidden md:flex items-center gap-6 lg:gap-7"
        >
          {NAV_ITEMS.map((item) => {
            const isActive = currentRoute === item.route;
            return (
              <a
                key={item.route}
                href={item.route}
                aria-current={isActive ? 'page' : undefined}
                onClick={(e) => handleLinkClick(e, item.route)}
                className={`relative text-sm font-medium whitespace-nowrap shrink-0 transition-colors pb-1 border-b ${
                  isActive
                    ? 'text-[#3FE0A3] border-[#3FE0A3]'
                    : 'text-[#B2BBB6] border-transparent hover:text-[#F4F5F2] hover:border-white/30'
                }`}
              >
                {item.label}
              </a>
            );
          })}
        </nav>

        <div className="flex items-center gap-3 shrink-0">
          <button
            type="button"
            onClick={() => onOpenModal('discover')}
            className="hidden md:inline-flex h-10 items-center justify-center rounded-lg bg-[#3FE0A3] px-5 text-sm font-semibold text-[#070908] hover:bg-[#62E8B5] transition-colors whitespace-nowrap shrink-0"
          >
            Accès bientôt
          </button>

          <button
            type="button"
            onClick={() => setMobileOpen((prev) => !prev)}
            aria-expanded={mobileOpen}
            aria-controls="af-mobile-nav"
            aria-label={mobileOpen ? 'Fermer le menu' : 'Ouvrir le menu'}
            className="md:hidden inline-flex h-11 w-11 items-center justify-center rounded-lg border border-white/12 text-[#F4F5F2] hover:bg-white/6 transition-colors"
          >
            {mobileOpen ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
          </button>
        </div>
      </div>

      {/* Menu mobile accessible */}
      {mobileOpen ? (
        <div
          id="af-mobile-nav"
          className="md:hidden border-t border-white/10 bg-[#070908] px-5 pb-6 pt-4"
        >
          <nav aria-label="Navigation mobile" className="flex flex-col">
            {NAV_ITEMS.map((item) => {
              const isActive = currentRoute === item.route;
              return (
                <a
                  key={item.route}
                  href={item.route}
                  onClick={(e) => handleLinkClick(e, item.route)}
                  className={`flex min-h-[48px] items-center border-b border-white/6 text-base font-medium transition-colors ${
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
            className="mt-5 flex h-12 w-full items-center justify-center rounded-lg bg-[#3FE0A3] px-5 text-sm font-semibold text-[#070908] hover:bg-[#62E8B5] transition-colors"
          >
            Accès bientôt
          </button>
        </div>
      ) : null}
    </header>
  );
}
