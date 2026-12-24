import type { AppRoute } from '../navigation/Header';
import { FooterScene3D } from '../three/FooterScene3D';

interface FooterProps {
  onNavigate: (route: AppRoute, sectionId?: string) => void;
  onOpenPrivacySettings: () => void;
}

export function Footer({ onNavigate, onOpenPrivacySettings }: FooterProps) {
  const linkAction = (
    e: React.MouseEvent<HTMLAnchorElement>,
    route: AppRoute
  ) => {
    e.preventDefault();
    onNavigate(route);
  };

  return (
    <footer className="relative overflow-hidden bg-[#070908] hairline-t pt-20 pb-24 sm:pb-28">
      {/* Scène 3D Three.js d'horizon architectural + voiture GT en circulation */}
      <FooterScene3D />
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-0 bg-gradient-to-b from-[#070908]/92 via-[#070908]/76 to-[#070908]/35"
      />

      <div className="relative z-10 mx-auto max-w-[1380px] px-5 sm:px-8 lg:px-10">
        <div className="grid gap-12 sm:grid-cols-2 lg:grid-cols-12 pb-14 border-b border-white/10">
          <div className="lg:col-span-5">
            <a
              href="/"
              onClick={(e) => linkAction(e, '/')}
              className="inline-block"
            >
              <img src="/logo-flipus.webp" alt="Flipus" width={400} height={194} className="h-16 w-auto" />
            </a>
            <p className="mt-4 max-w-sm text-sm leading-relaxed text-[#A8B3AD]">
              Copilote intelligent d’achat-revente et d’import-export automobile
              conçu pour structurer le sourcing européen, l’analyse de
              rentabilité, la vigilance anti-arnaque et le pilotage de stock.
            </p>
          </div>

          <div className="lg:col-span-2">
            <h3 className="text-xs font-semibold text-[#F4F5F2] mb-4">
              Pages
            </h3>
            <ul className="space-y-2.5 text-sm text-[#A8B3AD]">
              <li>
                <a href="/" onClick={(e) => linkAction(e, '/')} className="hover:text-[#F4F5F2] transition-colors">
                  Accueil
                </a>
              </li>
              <li>
                <a href="/marches" onClick={(e) => linkAction(e, '/marches')} className="hover:text-[#F4F5F2] transition-colors">
                  Marchés & Import
                </a>
              </li>
              <li>
                <a href="/produit" onClick={(e) => linkAction(e, '/produit')} className="hover:text-[#F4F5F2] transition-colors">
                  Produit
                </a>
              </li>
              <li>
                <a href="/ia" onClick={(e) => linkAction(e, '/ia')} className="hover:text-[#F4F5F2] transition-colors">
                  IA Gemini
                </a>
              </li>
              <li>
                <a href="/tarifs" onClick={(e) => linkAction(e, '/tarifs')} className="hover:text-[#F4F5F2] transition-colors">
                  Tarifs
                </a>
              </li>
              <li>
                <a href="/faq" onClick={(e) => linkAction(e, '/faq')} className="hover:text-[#F4F5F2] transition-colors">
                  FAQ & Profils
                </a>
              </li>
            </ul>
          </div>

          <div className="lg:col-span-2">
            <h3 className="text-xs font-semibold text-[#F4F5F2] mb-4">
              Légal
            </h3>
            <ul className="space-y-2.5 text-sm text-[#A8B3AD]">
              <li>
                <a
                  href="/confidentialite"
                  onClick={(e) => linkAction(e, '/confidentialite')}
                  className="hover:text-[#F4F5F2] transition-colors"
                >
                  Confidentialité
                </a>
              </li>
              <li>
                <a
                  href="/mentions-legales"
                  onClick={(e) => linkAction(e, '/mentions-legales')}
                  className="hover:text-[#F4F5F2] transition-colors"
                >
                  Mentions légales
                </a>
              </li>
              <li>
                <a
                  href="/conditions"
                  onClick={(e) => linkAction(e, '/conditions')}
                  className="hover:text-[#F4F5F2] transition-colors"
                >
                  Conditions d’utilisation
                </a>
              </li>
              <li>
                <button
                  type="button"
                  onClick={onOpenPrivacySettings}
                  className="text-left hover:text-[#F4F5F2] transition-colors"
                >
                  Préférences cookies
                </button>
              </li>
            </ul>
          </div>

          <div className="lg:col-span-3">
            <h3 className="text-xs font-semibold text-[#F4F5F2] mb-4">
              Contact & référence
            </h3>
            <ul className="space-y-2.5 text-sm text-[#A8B3AD]">
              <li>
                <a
                  href="/contact"
                  onClick={(e) => linkAction(e, '/contact')}
                  className="hover:text-[#F4F5F2] transition-colors"
                >
                  Contacter l’équipe
                </a>
              </li>
              <li>
                <a
                  href="https://github.com/Sentinelle-digital/Autoflipus"
                  target="_blank"
                  rel="noopener noreferrer"
                  className="hover:text-[#F4F5F2] transition-colors"
                >
                  Dépôt GitHub officiel
                </a>
              </li>
            </ul>
          </div>
        </div>

        <div className="pt-8 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 text-xs text-[#8F9A94]">
          <p>© {new Date().getFullYear()} Flipus. Tous droits réservés.</p>
          <p className="text-left sm:text-right">
            Démonstrations fictives à titre illustratif · Modèle 3D : vicent091036 (CC BY 4.0)
          </p>
        </div>
      </div>
    </footer>
  );
}
