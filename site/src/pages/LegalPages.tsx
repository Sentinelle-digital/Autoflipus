import { ArrowLeft } from 'lucide-react';
import type { AppRoute } from '../components/navigation/Header';

interface LegalPageProps {
  route: '/contact' | '/confidentialite' | '/mentions-legales' | '/conditions';
  onNavigate: (route: AppRoute) => void;
}

export function LegalPages({ route, onNavigate }: LegalPageProps) {
  return (
    <div className="pt-28 pb-24 bg-[#070908] min-h-screen">
      <div className="mx-auto max-w-3xl px-5 sm:px-8">
        <button
          type="button"
          onClick={() => onNavigate('/')}
          className="inline-flex items-center gap-2 text-xs font-medium text-[#9AA59F] hover:text-[#3FE0A3] transition-colors mb-8"
        >
          <ArrowLeft className="h-3.5 w-3.5" />
          <span>Retour à l’accueil</span>
        </button>

        {route === '/contact' ? (
          <div>
            <p className="text-xs font-medium text-[#3FE0A3] mb-3">Contact</p>
            <h1 className="font-display text-3xl sm:text-4xl font-semibold text-[#F4F5F2]">
              Contacter l’équipe Flipus
            </h1>
            <p className="mt-4 text-base leading-relaxed text-[#B2BBB6]">
              Une question sur l’application, le sourcing européen ou l’offre
              Business ? Notre adresse de contact sera publiée ici très
              prochainement.
            </p>
            <div className="mt-8 flex flex-wrap gap-3">
              <button
                type="button"
                onClick={() => onNavigate('/faq')}
                className="inline-flex h-11 items-center justify-center rounded-lg bg-[#3FE0A3] px-6 text-sm font-semibold text-[#070908] hover:bg-[#62E8B5] transition-colors"
              >
                Lire la FAQ
              </button>
              <button
                type="button"
                onClick={() => onNavigate('/produit')}
                className="inline-flex h-11 items-center justify-center rounded-lg border border-white/15 px-6 text-sm font-medium text-[#F4F5F2] hover:border-white/35 transition-colors"
              >
                Voir le produit
              </button>
            </div>
          </div>
        ) : route === '/confidentialite' ? (
          <article className="space-y-6 text-sm leading-relaxed text-[#B2BBB6]">
            <div>
              <p className="text-xs font-medium text-[#3FE0A3] mb-3">RGPD</p>
              <h1 className="font-display text-3xl sm:text-4xl font-semibold text-[#F4F5F2]">
                Politique de confidentialité
              </h1>
            </div>
            <section className="space-y-2 border-t border-white/8 pt-6">
              <h2 className="text-lg font-semibold text-[#F4F5F2]">
                1. Nature de cette vitrine
              </h2>
              <p>
                Ce site présente le produit Flipus. Aucun traceur
                publicitaire, aucun pixel de suivi tiers et aucune authentification
                ne sont activés par défaut lors de votre navigation.
              </p>
            </section>
            <section className="space-y-2 border-t border-white/8 pt-6">
              <h2 className="text-lg font-semibold text-[#F4F5F2]">
                2. Cookies et stockage local
              </h2>
              <p>
                Seules vos préférences éventuelles de confidentialité peuvent
                être mémorisées localement dans votre navigateur. Vous pouvez
                modifier ou réinitialiser ce choix à tout moment depuis le lien
                « Préférences cookies » du pied de page.
              </p>
            </section>
            <section className="space-y-2 border-t border-white/8 pt-6">
              <h2 className="text-lg font-semibold text-[#F4F5F2]">
                3. Protection des données et clés API
              </h2>
              <p>
                Aucune clé secrète ni accès direct aux services Firebase ou
                Gemini n’est exposé côté navigateur sur ce site vitrine. Dans
                l’application mobile réelle, l’import depuis WhatsApp ou Facebook
                repose exclusivement sur un partage ou collage volontaire de
                l’utilisateur, sans lecture automatique des conversations privées.
              </p>
            </section>
            <section className="space-y-2 border-t border-white/8 pt-6">
              <h2 className="text-lg font-semibold text-[#F4F5F2]">
                4. Responsable de traitement & droits RGPD
              </h2>
              <p>
                Raison sociale, adresse et délégué à la protection des données :
                en cours de publication. Conformément au
                RGPD, vous disposez des droits d’accès, de rectification,
                d’effacement et d’opposition sur vos données personnelles.
              </p>
            </section>
          </article>
        ) : route === '/mentions-legales' ? (
          <article className="space-y-6 text-sm leading-relaxed text-[#B2BBB6]">
            <div>
              <p className="text-xs font-medium text-[#3FE0A3] mb-3">
                Informations réglementaires
              </p>
              <h1 className="font-display text-3xl sm:text-4xl font-semibold text-[#F4F5F2]">
                Mentions légales
              </h1>
            </div>
            <section className="space-y-2 border-t border-white/8 pt-6">
              <h2 className="text-lg font-semibold text-[#F4F5F2]">
                Éditeur du site
              </h2>
              <p>
                Projet : Flipus
                <br />
                Entité juridique / raison sociale : en cours de publication
                <br />
                Adresse du siège : en cours de publication
                <br />
                Numéro d’entreprise / TVA : en cours de publication
                <br />
                Email de contact officiel : en cours de publication
              </p>
            </section>
            <section className="space-y-2 border-t border-white/8 pt-6">
              <h2 className="text-lg font-semibold text-[#F4F5F2]">
                Hébergement
              </h2>
              <p>
                Cloudflare, Inc., 101 Townsend Street, San Francisco, CA 94107,
                États-Unis (cloudflare.com).
              </p>
            </section>
            <section className="space-y-2 border-t border-white/8 pt-6">
              <h2 className="text-lg font-semibold text-[#F4F5F2]">
                Propriété intellectuelle
              </h2>
              <p>
                Les textes, compositions, interfaces de démonstration et
                visuels générés spécifiquement pour cette présentation sont
                réservés à l’éditeur. Les noms de constructeurs cités dans les
                exemples fictifs restent la propriété de leurs titulaires
                respectifs.
              </p>
            </section>
          </article>
        ) : (
          <article className="space-y-6 text-sm leading-relaxed text-[#B2BBB6]">
            <div>
              <p className="text-xs font-medium text-[#3FE0A3] mb-3">Cadre</p>
              <h1 className="font-display text-3xl sm:text-4xl font-semibold text-[#F4F5F2]">
                Conditions d’utilisation
              </h1>
            </div>
            <section className="space-y-2 border-t border-white/8 pt-6">
              <h2 className="text-lg font-semibold text-[#F4F5F2]">
                1. Caractère informatif des démonstrations
              </h2>
              <p>
                Les annonces, calculs de marge, scores de risque, messages de
                négociation et fiches de stock présentés sur ce site sont des
                exemples fictifs destinés à illustrer les capacités de
                l’application Android Flipus.
              </p>
            </section>
            <section className="space-y-2 border-t border-white/8 pt-6">
              <h2 className="text-lg font-semibold text-[#F4F5F2]">
                2. Absence de garantie anti-arnaque ou fiscale
              </h2>
              <p>
                Le radar anti-arnaque constitue une aide à la vigilance et ne
                garantit jamais l’absence de fraude ou de défaut caché. Les
                informations relatives à l’importation, à la TVA, aux droits de
                douane hors UE et aux LEZ sont susceptibles d’évoluer et
                doivent être vérifiées auprès des autorités compétentes.
              </p>
            </section>
            <section className="space-y-2 border-t border-white/8 pt-6">
              <h2 className="text-lg font-semibold text-[#F4F5F2]">
                3. Tarification indicative et absence de paiement
              </h2>
              <p>
                L’affichage des offres Pro et Business sur ce site ne constitue
                pas une offre contractuelle ferme tant que les tarifs n’ont pas
                été officiellement validés. Aucun paiement réel n’est collecté
                via cette vitrine.
              </p>
            </section>
          </article>
        )}
      </div>
    </div>
  );
}
