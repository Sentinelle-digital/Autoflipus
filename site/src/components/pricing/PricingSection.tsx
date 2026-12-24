import { Check } from 'lucide-react';
import { PRICING_COMPARISON, PRICING_PLANS, type PricingPlan } from '../../data/pricing';
import type { AccessModalMode } from '../ui/EarlyAccessModal';

const MODAL_BY_PLAN: Record<PricingPlan['id'], AccessModalMode> = {
  free: 'discover',
  pro: 'notify',
  business: 'contact',
};

const CARD_STYLE: Record<PricingPlan['id'], string> = {
  free: 'bg-white text-[#0B0F0D]',
  pro: 'bg-[#3FE0A3] text-[#0B0F0D] lg:-my-5 lg:py-14',
  business: 'bg-[#0B0F0D] text-white',
};

interface PricingSectionProps {
  title?: string;
  showComparison?: boolean;
  onOpenModal: (mode: AccessModalMode) => void;
}

export function PricingSection({ title, showComparison = false, onOpenModal }: PricingSectionProps) {
  return (
    <section className="bg-[#F1F3EE] py-24 text-[#0B0F0D] sm:py-32">
      <div className="mx-auto max-w-[1380px] px-5 sm:px-8 lg:px-10">
        {title ? (
          <h2 className="reveal mb-16 max-w-3xl font-display text-[clamp(2.2rem,4.8vw,4.2rem)] font-bold leading-[1.02] tracking-[-0.04em]">
            {title}
          </h2>
        ) : null}

        <div className="grid items-stretch gap-5 lg:grid-cols-3">
          {PRICING_PLANS.map((plan) => (
            <article
              key={plan.id}
              className={`reveal flex flex-col rounded-[28px] p-7 sm:p-10 ${CARD_STYLE[plan.id]}`}
            >
              <h3 className="font-display text-2xl font-bold">
                {plan.name}
                {plan.soon ? (
                  <span className="ml-3 rounded-full bg-white/14 px-3 py-1 align-middle font-sans text-sm font-semibold tracking-normal">
                    Bientôt
                  </span>
                ) : null}
                {plan.offer ? (
                  <span className="ml-3 inline-block rounded-full bg-[#0B0F0D] px-3 py-1 align-middle font-sans text-sm font-semibold tracking-normal text-white">
                    {plan.offer}
                  </span>
                ) : null}
              </h3>
              <p className="mt-6 flex flex-wrap items-baseline gap-x-2">
                <span className="font-display text-5xl font-bold tracking-[-0.05em] sm:text-6xl">
                  {plan.price}
                </span>
                {plan.per ? <span className="text-base font-medium">{plan.per}</span> : null}
              </p>
              <p className="mt-4 text-base font-medium">{plan.pitch}</p>
              <ul className="mb-10 mt-8 space-y-3.5 text-base leading-snug">
                {plan.features.map((f) => (
                  <li key={f} className="flex items-start gap-3">
                    <Check className="mt-0.5 h-5 w-5 shrink-0" strokeWidth={2.6} />
                    {f}
                  </li>
                ))}
              </ul>
              <button
                type="button"
                onClick={() => onOpenModal(MODAL_BY_PLAN[plan.id])}
                className={`mt-auto min-h-[56px] rounded-full px-6 text-base font-bold transition-colors ${
                  plan.soon
                    ? 'bg-white/14 text-white hover:bg-white/24'
                    : 'bg-[#0B0F0D] text-white hover:bg-[#26302B]'
                }`}
              >
                {plan.soon ? 'En savoir plus' : plan.offer ? 'Essayer Pro gratuitement' : `Choisir ${plan.name}`}
              </button>
            </article>
          ))}
        </div>
        <div className="mt-12 max-w-3xl space-y-3 text-base leading-relaxed text-[#47524C]">
          <p>
            Chaque nouveau compte reçoit 14 jours de Pro complet, une fois par personne et sans
            carte. Tant que l’abonnement n’est pas en vente, l’essai continue après les 14 jours.
            L’application vous prévient au moins 7 jours avant la vraie fin.
          </p>
          <p>
            Vous voulez garder Pro ensuite ? Touchez « Réserver Pro » dans l’application, page
            Compte. C’est sans carte et sans engagement.
          </p>
        </div>

        {showComparison ? (
          <div className="mt-24">
            <h2 className="font-display text-3xl font-bold tracking-[-0.03em] sm:text-4xl">
              Gratuit ou Pro ?
            </h2>
            <table className="mt-8 w-full border-collapse text-left text-base">
              <thead>
                <tr className="border-b-2 border-[#0B0F0D]">
                  <th className="py-4 pr-4 font-semibold">
                    <span className="sr-only">Fonction</span>
                  </th>
                  <th className="w-[24%] py-4 pr-4 font-display text-lg font-bold">Gratuit</th>
                  <th className="w-[30%] py-4 font-display text-lg font-bold">Pro</th>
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
