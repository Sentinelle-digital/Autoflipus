import { t } from '../../lib/i18n';
import { PRICING_COMPARISON, PRICING_PLANS, type PricingPlan } from '../../data/pricing';
import type { AccessModalMode } from '../ui/EarlyAccessModal';

const MODAL_BY_PLAN: Record<PricingPlan['id'], AccessModalMode> = {
  free: 'discover',
  pro: 'notify',
  business: 'contact',
};

interface PricingSectionProps {
  title?: string;
  showComparison?: boolean;
  onOpenModal: (mode: AccessModalMode) => void;
}

export function PricingSection({ title, showComparison = false, onOpenModal }: PricingSectionProps) {
  return (
    <section className="bg-[#EFF1EC] py-24 text-[#0B0F0D] sm:py-32">
      <div className="mx-auto max-w-[1380px] px-5 sm:px-8 lg:px-10">
        {title ? (
          <h2 className="reveal mb-16 max-w-3xl font-display text-[clamp(2rem,3.7vw,3.35rem)] font-semibold leading-[1.02] tracking-[-0.04em]">
            {title}
          </h2>
        ) : null}

        <div className="reveal grid overflow-hidden rounded-[14px] border border-[#0B0F0D]/15 bg-white lg:grid-cols-3">
          {PRICING_PLANS.map((plan) => (
            <article
              key={plan.id}
              className={`flex flex-col border-[#0B0F0D]/15 p-7 not-first:border-t sm:p-10 lg:not-first:border-l lg:not-first:border-t-0 ${
                plan.id === 'pro' ? 'bg-[#0B0F0D] text-white' : ''
              }`}
            >
              <h3 className="flex items-baseline justify-between gap-4 font-display text-2xl font-semibold">
                {plan.name}
                {plan.soon || plan.offer ? (
                  <span className="font-sans text-sm font-medium tracking-normal opacity-75">{plan.soon ? t('Bientôt') : plan.offer}</span>
                ) : null}
              </h3>
              <p className="mt-6 flex flex-wrap items-baseline gap-x-2">
                <span className="font-display text-5xl font-semibold tracking-[-0.045em]">{plan.price}</span>
                {plan.per ? <span className="text-base opacity-75">{plan.per}</span> : null}
              </p>
              <p className="mt-4 text-base opacity-75">{plan.pitch}</p>
              <ul className="mb-10 mt-8 text-base leading-snug">
                {plan.features.map((f) => (
                  <li key={f} className={`border-t py-3 ${plan.id === 'pro' ? 'border-white/14' : 'border-[#0B0F0D]/12'}`}>{f}</li>
                ))}
              </ul>
              <button
                type="button"
                onClick={() => onOpenModal(MODAL_BY_PLAN[plan.id])}
                className={`mt-auto ${plan.id === 'pro' ? 'btn-main' : 'btn-line'}`}
              >
                {plan.soon ? t('En savoir plus') : plan.offer ? t('Essayer Pro gratuitement') : t('Choisir Gratuit')}
              </button>
            </article>
          ))}
        </div>
        <div className="mt-12 max-w-3xl space-y-3 text-base leading-relaxed text-[#47524C]">
          <p>{t('Chaque nouveau compte reçoit 14 jours de Pro complet, une fois par personne et sans carte. Tant que l’abonnement n’est pas en vente, l’essai continue après les 14 jours. L’application vous prévient au moins 7 jours avant la vraie fin.')}</p>
          <p>{t('Vous voulez garder Pro ensuite ? Touchez « Réserver Pro » dans l’application, page Compte. C’est sans carte et sans engagement.')}</p>
        </div>

        {showComparison ? (
          <div className="mt-24">
            <h2 className="font-display text-3xl font-semibold tracking-[-0.03em] sm:text-4xl">{t('Gratuit ou Pro ?')}</h2>
            <table className="mt-8 w-full border-collapse text-left text-base">
              <thead>
                <tr className="border-b-2 border-[#0B0F0D]">
                  <th className="py-4 pr-4 font-semibold">
                    <span className="sr-only">{t('Fonction')}</span>
                  </th>
                  <th className="w-[24%] py-4 pr-4 font-display text-lg font-semibold">{t('Gratuit')}</th>
                  <th className="w-[30%] py-4 font-display text-lg font-semibold">Pro</th>
                </tr>
              </thead>
              <tbody>
                {PRICING_COMPARISON.map((row) => (
                  <tr key={row.feature} className="border-b border-[#0B0F0D]/12">
                    <th scope="row" className="py-4 pr-4 font-medium">{row.feature}</th>
                    <td className="py-4 pr-4 text-[#47524C]">{row.free}</td>
                    <td className="py-4 font-semibold">{row.pro}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : null}
      </div>
    </section>
  );
}
