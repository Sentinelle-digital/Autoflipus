import { t } from '../../lib/i18n';
import { lazy } from 'react';
import { preload } from 'react-dom';
import { Download } from 'lucide-react';
import { TRIAL_FACT } from '../../data/android';
import { ASSETS } from '../../data/assets';
import { canUse3D } from '../../lib/webgl';
import { SafeImage } from '../ui/SafeImage';
import { Lazy3D } from '../three/Lazy3D';
import type { AppRoute } from '../navigation/Header';

const HeroScene3D = lazy(() => import('../three/HeroScene3D'));

const FACTS = [
  { value: '1', label: t('seule recherche à taper, pas une par site') },
  { value: '6', label: t('pays, de la Belgique à l’Espagne') },
  { value: '4', label: t('langues pour écrire au vendeur') },
  { value: '0 €', label: t('pour commencer, sans carte') },
];

export function HomeHero({ onNavigate }: { onNavigate: (route: AppRoute) => void }) {
  // La voiture se télécharge en même temps que le code 3D, pas après.
  if (canUse3D()) preload('/models/ferrari.glb', { as: 'fetch', crossOrigin: 'anonymous' });

  return (
    <section className="relative flex min-h-[100svh] flex-col overflow-hidden bg-[#070908]">
      <Lazy3D
        eager
        className="absolute inset-0"
        scene={(onReady) => <HeroScene3D onReady={onReady} />}
        fallback={
          <SafeImage
            src={ASSETS.heroCoupe}
            alt=""
            loading="eager"
            className="fade-in absolute inset-0 h-full w-full object-cover object-[62%_50%]"
          />
        }
      />
      <div
        aria-hidden="true"
        className="absolute inset-0 bg-[linear-gradient(180deg,rgba(7,9,8,0.72)_0%,rgba(7,9,8,0.62)_45%,rgba(7,9,8,0.25)_75%,#070908_100%)] lg:bg-[linear-gradient(90deg,rgba(7,9,8,0.92)_0%,rgba(7,9,8,0.55)_42%,rgba(7,9,8,0)_70%),linear-gradient(0deg,#070908_0%,rgba(7,9,8,0)_30%)]"
      />

      <div
        aria-hidden="true"
        className="absolute inset-x-0 top-0 h-32 bg-gradient-to-b from-[#070908]/90 via-[#070908]/60 to-transparent"
      />

      <div className="relative z-10 mx-auto flex w-full max-w-[1380px] flex-1 items-start px-5 pb-10 pt-28 lg:items-center lg:pt-32 sm:px-8 lg:px-10">
        <div className="max-w-[44rem]">
          <h1 className="hero-in font-display text-[clamp(2.6rem,5.6vw,5.1rem)] font-semibold leading-[0.99] tracking-[-0.045em] text-white">{t('Connaissez votre marge avant d’acheter.')}</h1>
          <p className="hero-in mt-7 max-w-lg text-lg leading-relaxed text-[#D5DCD8] [animation-delay:120ms] sm:text-xl">{t('Cherchez dans six pays d’un coup. Flipus compte les frais et vous montre ce qu’il devrait vous rester, avant le premier appel.')}</p>
          <div className="hero-in mt-10 flex flex-wrap gap-3 [animation-delay:220ms]">
            <button type="button" onClick={() => onNavigate('/telecharger')} className="btn-main">
              <Download className="h-5 w-5" />
              <span>{t('Télécharger l’application')}</span>
            </button>
            <button type="button" onClick={() => onNavigate('/produit')} className="btn-ghost">{t('Comment ça marche')}</button>
          </div>
          <p className="hero-in mt-5 text-base font-medium text-[#D5DCD8] [animation-delay:300ms]">
            {TRIAL_FACT}
          </p>
        </div>
      </div>

      <dl className="wrap relative z-10 pb-10">
        <div className="grid grid-cols-2 border-t border-white/20 lg:grid-cols-4">
          {FACTS.map((fact) => (
            <div key={fact.label} className="flex flex-col-reverse justify-end pr-5 pt-5">
              <dt className="mt-1 max-w-[15rem] text-sm leading-snug text-[#C2CBC6] sm:text-base">{fact.label}</dt>
              <dd className="font-display text-3xl font-semibold tracking-[-0.03em] text-white sm:text-4xl">{fact.value}</dd>
            </div>
          ))}
        </div>
      </dl>
    </section>
  );
}
