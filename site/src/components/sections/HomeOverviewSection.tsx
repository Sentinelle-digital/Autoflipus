import { ArrowRight } from 'lucide-react';
import type { AppRoute } from '../navigation/Header';

interface HomeOverviewSectionProps {
  onNavigate: (route: AppRoute) => void;
}

const SITE_PAGES: {
  index: string;
  route: AppRoute;
  title: string;
  kicker: string;
  description: string;
  cta: string;
  span: string;
}[] = [
  {
    index: '01',
    route: '/marches',
    title: 'Marchés & Import-Export',
    kicker: 'BE · NL · LU · FR · DE · ES',
    description:
      'Explorez la carte européenne interactive, les couloirs d’importation détaillés (DE→BE, NL→FR, LU→BE, ES→FR), les documents obligatoires et les régimes TVA.',
    cta: 'Ouvrir les marchés',
    span: 'lg:col-span-7',
  },
  {
    index: '02',
    route: '/produit',
    title: 'Produit & démo interactive',
    kicker: '7 modules connectés',
    description:
      'Testez le sourcing, le simulateur de marge, le radar anti-arnaque, la négociation FR/NL, l’importation, le stock CRM (export CSV) et la veille.',
    cta: 'Explorer le produit',
    span: 'lg:col-span-5',
  },
  {
    index: '03',
    route: '/ia',
    title: 'Intelligence artificielle',
    kicker: 'Firebase AI / Gemini',
    description:
      'Découvrez comment une annonce brute devient une fiche structurée d’analyse tout en laissant l’utilisateur maître de ses décisions.',
    cta: 'Voir la page IA',
    span: 'lg:col-span-4',
  },
  {
    index: '04',
    route: '/tarifs',
    title: 'Tarifs & comparatif',
    kicker: 'Cartes 3D interactives',
    description:
      'Consultez les offres Gratuit (0 € validé), Pro (hypothèses à valider) et Business (à venir) avec leur comparatif complet.',
    cta: 'Consulter les tarifs',
    span: 'lg:col-span-4',
  },
  {
    index: '05',
    route: '/faq',
    title: 'Profils & FAQ',
    kicker: '11 réponses directes',
    description:
      'Vérifiez à quels profils d’acheteurs-revendeurs Flipus s’adresse et parcourez les réponses détaillées sur le produit réel.',
    cta: 'Lire la FAQ',
    span: 'lg:col-span-4',
  },
];

export function HomeOverviewSection({ onNavigate }: HomeOverviewSectionProps) {
  return (
    <section className="relative bg-[#070908] py-20 sm:py-28 hairline-t">
      <div className="mx-auto max-w-[1380px] px-5 sm:px-8 lg:px-10">
        <div className="max-w-2xl mb-12">
          <p className="text-xs font-medium tracking-[0.06em] text-[#3FE0A3] mb-3">
            Explorer Flipus
          </p>
          <h2 className="font-display text-[clamp(1.85rem,3.2vw,2.9rem)] font-semibold leading-[1.1] text-[#F4F5F2]">
            Chaque domaine dans un espace dédié.
          </h2>
          <p className="mt-4 text-base leading-relaxed text-[#B2BBB6]">
            Naviguez directement vers la rubrique qui vous intéresse grâce à une
            architecture claire et hiérarchisée.
          </p>
        </div>

        <div className="grid gap-6 lg:grid-cols-12">
          {SITE_PAGES.map((page) => (
            <button
              key={page.route}
              type="button"
              onClick={() => onNavigate(page.route)}
              className={`group text-left ${page.span} rounded-2xl border border-white/10 bg-[#111613] p-7 sm:p-8 flex flex-col justify-between transition-all duration-200 hover:border-[#3FE0A3]/45 hover:bg-[#141B17]`}
            >
              <div>
                <div className="flex items-center justify-between gap-4">
                  <span className="font-mono text-xs text-[#3FE0A3] tabular-nums">
                    {page.index}.
                  </span>
                  <span className="text-xs text-[#7F8A84]">{page.kicker}</span>
                </div>
                <h3 className="mt-4 font-display text-xl sm:text-2xl font-semibold text-[#F4F5F2] group-hover:text-[#3FE0A3] transition-colors">
                  {page.title}
                </h3>
                <p className="mt-3 text-sm leading-relaxed text-[#A8B3AD]">
                  {page.description}
                </p>
              </div>
              <div className="mt-7 pt-4 border-t border-white/8 inline-flex items-center gap-2 text-xs font-medium text-[#E6EAE7] group-hover:text-[#3FE0A3] transition-colors">
                <span>{page.cta}</span>
                <ArrowRight className="h-3.5 w-3.5 transition-transform group-hover:translate-x-1" />
              </div>
            </button>
          ))}
        </div>
      </div>
    </section>
  );
}
