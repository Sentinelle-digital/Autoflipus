import { ArrowRight, Check, ShieldCheck } from 'lucide-react';
import { ASSETS } from '../../data/assets';
import { SafeImage } from '../ui/SafeImage';
import type { AppRoute } from '../navigation/Header';

export function HomeFeatures({ onNavigate }: { onNavigate: (route: AppRoute) => void }) {
  return (
    <section className="bg-[#F1F3EE] py-24 text-[#0B0F0D] sm:py-32">
      <div className="mx-auto max-w-[1380px] px-5 sm:px-8 lg:px-10">
        <h2 className="reveal max-w-3xl font-display text-[clamp(2.2rem,4.8vw,4.2rem)] font-bold leading-[1.02] tracking-[-0.04em]">
          Un coup d’avance sur chaque affaire.
        </h2>

        <div className="mt-14 grid gap-5 lg:grid-cols-12">
          <article className="reveal relative flex min-h-[420px] flex-col justify-end overflow-hidden rounded-[28px] lg:col-span-7">
            <SafeImage
              src={ASSETS.demoTouring}
              alt="Break noir garé sous la pluie"
              className="absolute inset-0 h-full w-full object-cover"
            />
            <div
              aria-hidden="true"
              className="absolute inset-0 bg-gradient-to-t from-[#070908] via-[#070908]/45 to-transparent"
            />
            <div className="relative p-7 text-white sm:p-10">
              <ShieldCheck className="h-9 w-9 text-[#3FE0A3]" />
              <h3 className="mt-4 font-display text-3xl font-bold tracking-[-0.03em]">
                Repérez les annonces louches
              </h3>
              <p className="mt-3 max-w-md text-base leading-relaxed text-[#D5DCD8]">
                Prix trop bas, kilométrage bizarre, papiers manquants : Flipus
                vous montre ce qu’il faut vérifier avant de payer.
              </p>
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
              <h3 className="font-display text-3xl font-bold tracking-[-0.03em]">
                Négociez en français et en néerlandais
              </h3>
              <p className="mt-3 text-base leading-relaxed text-[#10372A]">
                Le message est prêt. Vous relisez, vous envoyez.
              </p>
            </div>
          </article>

          <article className="reveal rounded-[28px] bg-white p-7 sm:p-10 lg:col-span-5">
            <h3 className="font-display text-3xl font-bold tracking-[-0.03em]">
              Importez sans rien oublier
            </h3>
            <ul className="mt-7 space-y-4 text-base font-medium">
              {['Certificat de conformité', 'Papiers du pays d’origine', 'Plaques de transit', 'Contrôle technique'].map((doc) => (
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
            >
              Voir les démarches par pays
              <ArrowRight className="h-4 w-4" />
            </button>
          </article>

          <article className="reveal grid gap-8 rounded-[28px] bg-[#0B0F0D] p-7 text-white sm:p-10 md:grid-cols-2 lg:col-span-7">
            <div>
              <h3 className="font-display text-3xl font-bold tracking-[-0.03em]">
                Gardez tout votre stock en poche
              </h3>
              <p className="mt-3 text-base leading-relaxed text-[#B2BBB6]">
                Achats, dépenses, ventes : vous savez à tout moment où est
                votre argent.
              </p>
            </div>
            <ul className="space-y-3 text-base">
              {[
                ['Audi Q8', 'En préparation'],
                ['Golf R', 'À négocier'],
                ['Audi RS6', 'En vente'],
                ['BMW 320d', 'Vendue'],
              ].map(([name, status]) => (
                <li
                  key={name}
                  className="flex items-center justify-between gap-4 rounded-2xl bg-white/7 px-5 py-3.5"
                >
                  <span className="font-semibold">{name}</span>
                  <span className={status === 'Vendue' ? 'text-[#3FE0A3]' : 'text-[#B2BBB6]'}>
                    {status}
                  </span>
                </li>
              ))}
            </ul>
          </article>
        </div>
      </div>
    </section>
  );
}
