import { useState } from 'react';
import { ChevronDown, Info, ArrowRight } from 'lucide-react';
import {
  PRICING_COMPARISON,
  PRICING_FAQ,
  PRICING_PLANS,
  PRICING_PUBLICATION_CONFIG,
  type PricingPlan,
} from '../../data/pricing';
import { PricingCard3D } from './PricingCard3D';
import type { AccessModalMode } from '../ui/EarlyAccessModal';
import type { AppRoute } from '../navigation/Header';

interface PricingSectionProps {
  compact?: boolean;
  onOpenModal: (mode: AccessModalMode) => void;
  onNavigate?: (route: AppRoute, sectionId?: string) => void;
}

export function PricingSection({
  compact = false,
  onOpenModal,
  onNavigate,
}: PricingSectionProps) {
  const [openFaqIndex, setOpenFaqIndex] = useState<number | null>(0);
  const [mobilePlanId, setMobilePlanId] = useState<PricingPlan['id']>('pro');
  // Respect strict de pricing.ts : n'affiche un sélecteur mensuel/annuel que si les prix sont validés
  const showBillingToggle = PRICING_PUBLICATION_CONFIG.validatedPublicPrices;

  const handlePlanCta = (action: PricingPlan['ctaAction']) => {
    if (action === 'download') onOpenModal('discover');
    else if (action === 'notify') onOpenModal('notify');
    else onOpenModal('contact');
  };

  const activeMobilePlan =
    PRICING_PLANS.find((p) => p.id === mobilePlanId) ?? PRICING_PLANS[1];

  return (
    <section
      id="tarifs"
      className="relative bg-[#070908] py-24 sm:py-32 hairline-t"
    >
      <div className="mx-auto max-w-[1380px] px-5 sm:px-8 lg:px-10">
        {/* En-tête */}
        <div className="grid gap-8 lg:grid-cols-12 lg:items-end mb-12">
          <div className="lg:col-span-7">
            <p className="text-xs font-medium tracking-[0.06em] text-[#3FE0A3] mb-4">
              Tarification transparente
            </p>
            <h2 className="font-display text-[clamp(1.9rem,3.4vw,3.1rem)] font-semibold leading-[1.1] text-[#F4F5F2]">
              Des offres alignées sur l’état réel du produit.
            </h2>
          </div>
          <div className="lg:col-span-5">
            <p className="text-base leading-relaxed text-[#B2BBB6]">
              Commencez avec le socle local Gratuit. Les tarifs Pro et Business
              restent clairement identifiés comme hypothèses documentées tant
              que leur validation commerciale finale n’est pas publiée.
            </p>
          </div>
        </div>

        {/* Bandeau de publication tarifaire contrôlé */}
        <div className="mb-12 rounded-xl border border-white/10 bg-[#0D120F] p-5 flex items-start gap-3.5">
          <Info className="h-4 w-4 text-[#3FE0A3] shrink-0 mt-0.5" />
          <div className="text-xs sm:text-sm leading-relaxed text-[#B2BBB6]">
            <span className="font-semibold text-[#F4F5F2]">
              {PRICING_PUBLICATION_CONFIG.publicationBannerTitle} —{' '}
            </span>
            {PRICING_PUBLICATION_CONFIG.publicationBannerText}
          </div>
        </div>

        {showBillingToggle ? null : (
          <p className="mb-6 text-xs text-[#7F8A84]">
            Note : aucun sélecteur commercial mensuel / annuel ni aucune remise
            ne sont activés tant que la grille tarifaire définitive n’est pas
            validée.
          </p>
        )}

        {/* Les 3 offres distinctes en cartes 3D avec halo lumineux */}
        <div className="grid gap-8 lg:grid-cols-3 items-stretch pt-2 pb-4">
          {PRICING_PLANS.map((plan) => (
            <PricingCard3D
              key={plan.id}
              plan={plan}
              onAction={handlePlanCta}
            />
          ))}
        </div>

        {/* Lien vers la page complète si affiché en aperçu sur l'accueil */}
        {compact && onNavigate ? (
          <div className="mt-10 flex justify-center">
            <button
              type="button"
              onClick={() => onNavigate('/tarifs')}
              className="inline-flex h-11 items-center gap-2 rounded-lg border border-white/14 bg-[#0D110F] px-6 text-sm font-medium text-[#F4F5F2] hover:border-[#3FE0A3]/60 hover:text-[#3FE0A3] transition-colors"
            >
              <span>Consulter le tableau comparatif complet et la FAQ tarifs</span>
              <ArrowRight className="h-4 w-4" />
            </button>
          </div>
        ) : (
          <>
            {/* Tableau comparatif desktop */}
            <div className="mt-20">
              <h3 className="font-display text-2xl font-semibold text-[#F4F5F2] mb-2">
                Comparatif détaillé par fonctionnalité
              </h3>
              <p className="text-sm text-[#8F9A94] mb-8">
                Lecture claire de ce qui est inclus aujourd’hui, prévu pour Pro
                ou en préparation pour Business.
              </p>

              {/* Desktop / Tablette */}
              <div className="hidden md:block overflow-hidden rounded-2xl border border-white/10 bg-[#0D110F]">
                <table className="w-full text-left border-collapse">
                  <thead>
                    <tr className="border-b border-white/10 bg-[#111613] text-xs">
                      <th className="py-4 px-6 font-medium text-[#8F9A94] w-[42%]">
                        Fonctionnalité
                      </th>
                      <th className="py-4 px-5 font-semibold text-[#F4F5F2] text-center">
                        Gratuit
                      </th>
                      <th className="py-4 px-5 font-semibold text-[#3FE0A3] text-center">
                        Pro (à valider)
                      </th>
                      <th className="py-4 px-5 font-semibold text-[#B2BBB6] text-center">
                        Business (à venir)
                      </th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-white/8 text-sm">
                    {PRICING_COMPARISON.map((row) => (
                      <tr key={row.feature} className="hover:bg-white/[0.02]">
                        <td className="py-4 px-6">
                          <p className="text-[#F4F5F2]">{row.feature}</p>
                          <p className="text-[11px] text-[#7F8A84] mt-0.5">
                            {row.category}
                            {row.caveat ? ` · ${row.caveat}` : ''}
                          </p>
                        </td>
                        <td className="py-4 px-5 text-center font-mono text-xs text-[#C7D0CB]">
                          {row.free}
                        </td>
                        <td className="py-4 px-5 text-center font-mono text-xs text-[#3FE0A3]">
                          {row.pro}
                        </td>
                        <td className="py-4 px-5 text-center font-mono text-xs text-[#8F9A94]">
                          {row.business}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>

              {/* Mobile sans écrasement des colonnes : sélecteur d'offre */}
              <div className="md:hidden space-y-4">
                <div className="flex rounded-lg border border-white/10 bg-[#0D110F] p-1">
                  {PRICING_PLANS.map((plan) => (
                    <button
                      key={plan.id}
                      type="button"
                      onClick={() => setMobilePlanId(plan.id)}
                      className={`flex-1 rounded-md py-2 text-xs font-medium transition-colors ${
                        mobilePlanId === plan.id
                          ? 'bg-[#0F241C] text-[#3FE0A3]'
                          : 'text-[#8F9A94]'
                      }`}
                    >
                      {plan.name}
                    </button>
                  ))}
                </div>

                <div className="rounded-xl border border-white/10 bg-[#0D110F] divide-y divide-white/8">
                  {PRICING_COMPARISON.map((row) => {
                    const value =
                      activeMobilePlan.id === 'free'
                        ? row.free
                        : activeMobilePlan.id === 'pro'
                          ? row.pro
                          : row.business;
                    return (
                      <div key={row.feature} className="p-4 flex items-start justify-between gap-4">
                        <div className="min-w-0">
                          <p className="text-sm text-[#F4F5F2]">{row.feature}</p>
                          {row.caveat ? (
                            <p className="text-[11px] text-[#7F8A84] mt-1">
                              {row.caveat}
                            </p>
                          ) : null}
                        </div>
                        <span className="font-mono text-xs text-[#3FE0A3] text-right shrink-0">
                          {value}
                        </span>
                      </div>
                    );
                  })}
                </div>
              </div>
            </div>

            {/* FAQ tarifaire */}
            <div className="mt-20 max-w-3xl">
              <h3 className="font-display text-2xl font-semibold text-[#F4F5F2] mb-6">
                Questions fréquentes sur les tarifs
              </h3>
              <div className="divide-y divide-white/10 border-y border-white/10">
                {PRICING_FAQ.map((item, idx) => {
                  const open = openFaqIndex === idx;
                  return (
                    <div key={item.question}>
                      <button
                        type="button"
                        onClick={() => setOpenFaqIndex(open ? null : idx)}
                        aria-expanded={open}
                        className="flex w-full items-center justify-between gap-4 py-5 text-left"
                      >
                        <span className="text-base font-medium text-[#F4F5F2]">
                          {item.question}
                        </span>
                        <ChevronDown
                          className={`h-4 w-4 text-[#8F9A94] shrink-0 transition-transform duration-200 ${
                            open ? 'rotate-180 text-[#3FE0A3]' : ''
                          }`}
                        />
                      </button>
                      {open ? (
                        <p className="pb-5 text-sm leading-relaxed text-[#A8B3AD]">
                          {item.answer}
                        </p>
                      ) : null}
                    </div>
                  );
                })}
              </div>
            </div>
          </>
        )}
      </div>
    </section>
  );
}
