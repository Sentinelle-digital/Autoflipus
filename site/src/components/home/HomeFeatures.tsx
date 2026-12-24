import { t } from '../../lib/i18n';
import { ArrowRight, Check, ShieldCheck } from 'lucide-react';
import { ASSETS } from '../../data/assets';
import { SafeImage } from '../ui/SafeImage';
import type { AppRoute } from '../navigation/Header';

export function HomeFeatures({ onNavigate }: { onNavigate: (route: AppRoute) => void }) {
  return (
    <section className="bg-[#F1F3EE] py-24 text-[#0B0F0D] sm:py-32">
      <div className="mx-auto max-w-[1380px] px-5 sm:px-8 lg:px-10">
        <h2 className="reveal max-w-3xl font-display text-[clamp(2.2rem,4.8vw,4.2rem)] font-bold leading-[1.02] tracking-[-0.04em]">{t('Un coup d’avance sur chaque affaire.')}</h2>

        <div className="mt-14 grid gap-5 lg:grid-cols-12">
          <article className="reveal relative flex min-h-[420px] flex-col justify-end overflow-hidden rounded-[28px] lg:col-span-7">
            <SafeImage
              src={ASSETS.demoTouring}
              alt={t('Break noir garé sous la pluie')}
              className="absolute inset-0 h-full w-full object-cover"
            />
            <div
              aria-hidden="true"
              className="absolute inset-0 bg-gradient-to-t from-[#070908] via-[#070908]/45 to-transparent"
            />
            <div className="relative p-7 text-white sm:p-10">
              <ShieldCheck className="h-9 w-9 text-[#3FE0A3]" />
              <h3 className="mt-4 font-display text-3xl font-bold tracking-[-0.03em]">{t('Repérez les annonces louches')}</h3>
              <p className="mt-3 max-w-md text-base leading-relaxed text-[#D5DCD8]">{t('Prix trop bas, kilométrage bizarre, papiers manquants : Flipus vous montre ce qu’il faut vérifier avant de payer.')}</p>
            </div>
          </article>

          <article className="reveal flex flex-col justify-between gap-10 rounded-[28px] bg-[#3FE0A3] p-7 sm:p-10 lg:col-span-5">
            <div className="space-y-3 text-base font-medium leading-snug">
              <p className="max-w-[88%] rounded-3xl rounded-bl-md bg-white px-5 py-4">
                Bonjour, votre Golf R est-elle encore disponible ? Quel est
                votre prix export net ?
              </p>
              <p className="ml-auto max-w-[88%] rounded-3xl rounded-br-md bg-[#0B0F0D] px-5 py-4 text-white" lang="nl">
                Goedendag, is uw Golf R nog beschikbaar? Wat is uw netto
                exportprijs?
              </p>
            </div>
            <div>
              <h3 className="font-display text-3xl font-bold tracking-[-0.03em]">{t('Négociez en français et en néerlandais')}</h3>
              <p className="mt-3 text-base leading-relaxed text-[#10372A]">{t('Le message est prêt. Vous relisez, vous envoyez.')}</p>
            </div>
          </article>

          <article className="reveal rounded-[28px] bg-white p-7 sm:p-10 lg:col-span-5">
            <h3 className="font-display text-3xl font-bold tracking-[-0.03em]">{t('Importez sans rien oublier')}</h3>
            <ul className="mt-7 space-y-4 text-base font-medium">
              {[t('Certificat de conformité'), t('Papiers du pays d’origine'), t('Plaques de transit'), t('Contrôle technique')].map((doc) => (
                <li key={doc} className="flex items-center gap-3">
                  <span className="grid h-7 w-7 shrink-0 place-items-center rounded-full bg-[#3FE0A3]">
                    <Check className="h-4 w-4" strokeWidth={3} />
                  </span>
                  {doc}
                </li>
              ))}
            </ul>
            <button
              type="button"
              onClick={() => onNavigate('/marches')}
              className="mt-8 inline-flex min-h-[44px] items-center gap-2 text-base font-bold underline decoration-[#3FE0A3] decoration-[3px] underline-offset-8"
            >{t('Voir les démarches par pays')}<ArrowRight className="h-4 w-4" />
            </button>
          </article>

          <article className="reveal grid gap-8 rounded-[28px] bg-[#0B0F0D] p-7 text-white sm:p-10 md:grid-cols-2 lg:col-span-7">
            <div>
              <h3 className="font-display text-3xl font-bold tracking-[-0.03em]">{t('Gardez tout votre stock en poche')}</h3>
              <p className="mt-3 text-base leading-relaxed text-[#B2BBB6]">{t('Achats, dépenses, ventes : vous savez à tout moment où est votre argent.')}</p>
            </div>
            <ul className="space-y-3 text-base">
              {[
                ['Audi Q8', t('En préparation')],
                ['Golf R', t('À négocier')],
                ['Audi RS6', t('En vente')],
                ['BMW 320d', t('Vendue')],
              ].map(([name, status]) => (
                <li
                  key={name}
                  className="flex items-center justify-between gap-4 rounded-2xl bg-white/7 px-5 py-3.5"
                >
                  <span className="font-semibold">{name}</span>
                  <span className={status === t('Vendue') ? 'text-[#3FE0A3]' : 'text-[#B2BBB6]'}>
                    {status}
                  </span>
                </li>
              ))}
            </ul>
          </article>

          <article className="reveal grid items-center gap-10 rounded-[28px] bg-white p-7 sm:p-10 lg:col-span-12 lg:grid-cols-2">
            <div>
              <h3 className="font-display text-3xl font-bold tracking-[-0.03em]">{t('Une plaque néerlandaise ? Vérifiez-la.')}</h3>
              <p className="mt-3 max-w-lg text-base leading-relaxed text-[#47524C]">{t('Recopiez la plaque dans l’application : Flipus interroge le registre officiel néerlandais (RDW). C’est gratuit.')}</p>
              <p
                aria-hidden="true"
                className="mt-7 inline-flex overflow-hidden rounded-xl border-2 border-[#0B0F0D] bg-[#F7C325] font-display text-4xl font-bold tracking-[0.04em]"
              >
                <span className="grid place-items-end bg-[#1F4FB5] px-2 pb-1.5 font-sans text-sm text-white">NL</span>
                <span className="px-5 py-2.5">AB-123-C</span>
              </p>
            </div>
            <ul className="space-y-4 text-base font-medium">
              {[
                t('Kilométrage logique ou non'),
                t('Contrôle technique valable ou expiré'),
                t('Rappel du constructeur à réparer'),
                t('Voiture déjà importée, exportée ou ancien taxi'),
              ].map((point) => (
                <li key={point} className="flex items-center gap-3">
                  <span className="grid h-7 w-7 shrink-0 place-items-center rounded-full bg-[#3FE0A3]">
                    <Check className="h-4 w-4" strokeWidth={3} />
                  </span>
                  {point}
                </li>
              ))}
            </ul>
          </article>
        </div>
      </div>
    </section>
  );
}
