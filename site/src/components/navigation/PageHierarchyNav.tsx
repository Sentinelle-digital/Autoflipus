import { ArrowLeft, ArrowRight } from 'lucide-react';
import type { AppRoute } from './Header';

export const PAGE_HIERARCHY: {
  route: AppRoute;
  label: string;
  shortDesc: string;
}[] = [
  { route: '/', label: 'Accueil', shortDesc: 'Vue d’ensemble & S26 3D' },
  { route: '/marches', label: 'Marchés & Import', shortDesc: '6 pays UE & dossiers' },
  { route: '/produit', label: 'Produit', shortDesc: '7 modules interactifs' },
  { route: '/ia', label: 'IA Gemini', shortDesc: 'Extraction & analyse' },
  { route: '/tarifs', label: 'Tarifs', shortDesc: 'Cartes 3D & comparatif' },
  { route: '/faq', label: 'FAQ & Profils', shortDesc: 'Réponses & métiers' },
];

interface PageBreadcrumbProps {
  currentRoute: AppRoute;
  title: string;
  kicker: string;
  subtitle: string;
  onNavigate: (route: AppRoute) => void;
}

export function PageHeaderBlock({
  currentRoute,
  title,
  kicker,
  subtitle,
  onNavigate,
}: PageBreadcrumbProps) {
  const currentIndex = PAGE_HIERARCHY.findIndex((p) => p.route === currentRoute);

  return (
    <section className="relative pt-28 pb-12 sm:pt-32 sm:pb-16 bg-[#070908] overflow-hidden">
      <div
        aria-hidden="true"
        className="pointer-events-none absolute -top-20 right-[10%] h-72 w-72 rounded-full bg-[#3FE0A3]/10 blur-3xl"
      />
      <div className="relative z-10 mx-auto max-w-[1380px] px-5 sm:px-8 lg:px-10">
        {/* Fil d'Ariane clair pour la hiérarchie du site */}
        <nav
          aria-label="Fil d’Ariane"
          className="flex flex-wrap items-center gap-2 text-xs text-[#7F8A84] mb-6"
        >
          <button
            type="button"
            onClick={() => onNavigate('/')}
            className="hover:text-[#F4F5F2] transition-colors"
          >
            Accueil
          </button>
          <span aria-hidden="true">/</span>
          <span className="text-[#3FE0A3] font-medium">
            {PAGE_HIERARCHY[currentIndex]?.label ?? title}
          </span>
        </nav>

        <p className="text-xs font-medium tracking-[0.06em] text-[#3FE0A3] mb-3">
          {kicker}
        </p>
        <h1 className="font-display text-[clamp(2.2rem,4.2vw,3.65rem)] font-semibold leading-[1.06] text-[#F4F5F2] max-w-4xl">
          {title}
        </h1>
        <p className="mt-5 max-w-2xl text-base sm:text-lg leading-relaxed text-[#B2BBB6]">
          {subtitle}
        </p>
      </div>
    </section>
  );
}

interface PageStepFooterProps {
  currentRoute: AppRoute;
  onNavigate: (route: AppRoute) => void;
}

export function PageStepFooter({ currentRoute, onNavigate }: PageStepFooterProps) {
  const idx = PAGE_HIERARCHY.findIndex((p) => p.route === currentRoute);
  if (idx === -1) return null;

  const prev = idx > 0 ? PAGE_HIERARCHY[idx - 1] : null;
  const next = idx < PAGE_HIERARCHY.length - 1 ? PAGE_HIERARCHY[idx + 1] : null;

  return (
    <div className="bg-[#070908] hairline-t py-10">
      <div className="mx-auto max-w-[1380px] px-5 sm:px-8 lg:px-10 flex flex-col sm:flex-row items-stretch sm:items-center justify-between gap-4">
        {prev ? (
          <button
            type="button"
            onClick={() => onNavigate(prev.route)}
            className="group flex items-center gap-3 rounded-xl border border-white/10 bg-[#0D110F] px-5 py-3.5 text-left hover:border-[#3FE0A3]/40 transition-colors"
          >
            <ArrowLeft className="h-4 w-4 text-[#8F9A94] group-hover:text-[#3FE0A3] transition-colors shrink-0" />
            <div>
              <p className="text-[11px] text-[#7F8A84]">Page précédente</p>
              <p className="text-sm font-medium text-[#F4F5F2]">{prev.label}</p>
            </div>
          </button>
        ) : (
          <div />
        )}

        {next ? (
          <button
            type="button"
            onClick={() => onNavigate(next.route)}
            className="group flex items-center justify-between sm:justify-end gap-3 rounded-xl border border-white/10 bg-[#0D110F] px-5 py-3.5 text-right hover:border-[#3FE0A3]/40 transition-colors"
          >
            <div>
              <p className="text-[11px] text-[#7F8A84]">Page suivante</p>
              <p className="text-sm font-medium text-[#F4F5F2]">{next.label}</p>
            </div>
            <ArrowRight className="h-4 w-4 text-[#8F9A94] group-hover:text-[#3FE0A3] transition-colors shrink-0" />
          </button>
        ) : null}
      </div>
    </div>
  );
}
