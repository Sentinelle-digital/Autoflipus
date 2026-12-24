import { ArrowRight, Smartphone, ExternalLink } from 'lucide-react';
import { SamsungS26Mockup3D } from '../three/SamsungS26Mockup3D';
import type { AccessModalMode } from '../ui/EarlyAccessModal';
import type { AppRoute } from '../navigation/Header';

interface DownloadBannerProps {
  onOpenModal: (mode: AccessModalMode) => void;
  onNavigate?: (route: AppRoute) => void;
}

/**
 * Banderole de téléchargement éditoriale associée au mockup 3D Samsung S26.
 */
export function DownloadBanner({ onOpenModal, onNavigate }: DownloadBannerProps) {
  return (
    <section className="relative py-24 sm:py-32 hairline-t overflow-hidden bg-[linear-gradient(145deg,#070A09_0%,#0C1713_45%,#080D0B_100%)]">
      {/* Fond dégradé bokeh fluide sur toute la largeur sans cadre autour du téléphone */}
      <div aria-hidden="true" className="pointer-events-none absolute inset-0 overflow-hidden">
        <div className="absolute -top-24 left-[8%] h-[420px] w-[420px] rounded-full bg-[#3FE0A3]/16 blur-[110px]" />
        <div className="absolute top-[22%] left-[26%] h-[280px] w-[280px] rounded-full bg-[#7DF2C3]/10 blur-[90px]" />
        <div className="absolute bottom-[-80px] left-[16%] h-[340px] w-[340px] rounded-full bg-[#1C5440]/32 blur-[100px]" />
        <div className="absolute top-[14%] right-[8%] h-[300px] w-[300px] rounded-full bg-[#E8F1EC]/6 blur-[110px]" />
        <div className="absolute bottom-[12%] right-[22%] h-[220px] w-[220px] rounded-full bg-[#3FE0A3]/12 blur-[85px]" />
      </div>

      <div className="relative z-10 mx-auto max-w-[1380px] px-5 sm:px-8 lg:px-10">
        <div className="grid gap-10 lg:gap-14 lg:grid-cols-12 items-center">
          {/* Colonne gauche : Mockup 3D Samsung S26 flottant librement sur le bokeh */}
          <div className="lg:col-span-6 order-2 lg:order-1">
            <SamsungS26Mockup3D />
          </div>

          {/* Colonne droite : Banderole de téléchargement */}
          <div className="lg:col-span-6 order-1 lg:order-2">
            <div className="rounded-2xl border border-white/10 bg-[#111613] p-7 sm:p-10 relative overflow-hidden">
              <div
                aria-hidden="true"
                className="pointer-events-none absolute -top-24 -right-24 h-64 w-64 rounded-full bg-[#3FE0A3]/12 blur-3xl"
              />

              <div className="relative z-10">
                <p className="inline-flex items-center gap-2 text-xs font-medium text-[#3FE0A3] mb-4">
                  <Smartphone className="h-4 w-4" />
                  <span>Application Android native · Kotlin & Jetpack Compose</span>
                </p>

                <h2 className="font-display text-[clamp(1.85rem,3.2vw,2.75rem)] font-semibold leading-[1.1] text-[#F4F5F2]">
                  Flipus dans votre poche, prêt sur le terrain.
                </h2>

                <p className="mt-4 text-sm sm:text-base leading-relaxed text-[#B2BBB6]">
                  Analysez une annonce en déplacement, vérifiez les papiers
                  d’importation, calculez votre prix plafond et envoyez un
                  message de négociation FR / NL directement depuis votre
                  smartphone.
                </p>

                <div className="mt-7 grid grid-cols-3 gap-4 border-y border-white/8 py-5 text-xs">
                  <div>
                    <p className="text-[#7F8A84]">Plateforme</p>
                    <p className="mt-1 font-medium text-[#F4F5F2]">Android natif</p>
                  </div>
                  <div>
                    <p className="text-[#7F8A84]">Marchés</p>
                    <p className="mt-1 font-mono text-[#F4F5F2]">6 pays UE</p>
                  </div>
                  <div>
                    <p className="text-[#7F8A84]">Socle Gratuit</p>
                    <p className="mt-1 font-mono text-[#3FE0A3]">0 €</p>
                  </div>
                </div>

                {/* Actions de téléchargement officielles / à venir */}
                <div className="mt-7 flex flex-col sm:flex-row gap-3">
                  <button
                    type="button"
                    onClick={() => onOpenModal('discover')}
                    className="inline-flex h-12 items-center justify-center gap-2.5 rounded-lg bg-[#3FE0A3] px-6 text-sm font-semibold text-[#070908] hover:bg-[#62E8B5] transition-colors whitespace-nowrap"
                  >
                    <span>Accès bientôt disponible</span>
                    <ArrowRight className="h-4 w-4" />
                  </button>

                  <a
                    href="https://github.com/Sentinelle-digital/Autoflipus"
                    target="_blank"
                    rel="noopener noreferrer"
                    className="inline-flex h-12 items-center justify-center gap-2 rounded-lg border border-white/15 bg-[#0B0F0D] px-5 text-sm font-medium text-[#F4F5F2] hover:border-white/35 transition-colors whitespace-nowrap"
                  >
                    <span>Voir sur GitHub</span>
                    <ExternalLink className="h-3.5 w-3.5" />
                  </a>
                </div>

                {onNavigate ? (
                  <button
                    type="button"
                    onClick={() => onNavigate('/produit')}
                    className="mt-5 text-xs font-medium text-[#B2BBB6] hover:text-[#3FE0A3] underline underline-offset-4 transition-colors"
                  >
                    Tester les 7 modules interactifs dans la page Produit →
                  </button>
                ) : null}

                <p className="mt-4 text-[11px] leading-relaxed text-[#7F8A84]">
                  Le badge Google Play officiel sera activé dès l’ouverture
                  publique sur le store.
                </p>
              </div>
            </div>
          </div>
        </div>
      </div>
    </section>
  );
}
