import { t } from '../../lib/i18n';
import { ASSETS } from '../../data/assets';
import { SafeImage } from '../ui/SafeImage';

const STEPS = [
  {
    title: t('Trouvez'),
    text: t('Une seule recherche pour les annonces de six pays. Vous gardez vos critères, Flipus fait le tour.'),
    image: ASSETS.demoHatch,
    alt: t('Compacte sportive grise dans un showroom'),
  },
  {
    title: t('Calculez'),
    text: t('Transport, import, préparation : tout est compté. Vous connaissez le prix à ne pas dépasser.'),
    image: ASSETS.demoSuv,
    alt: t('SUV gris dans un garage en béton'),
  },
  {
    title: t('Revendez'),
    text: t('Suivez chaque voiture, chaque dépense et chaque vente, du premier message à la remise des clés.'),
    image: ASSETS.demoTouring,
    alt: t('Break noir sous la pluie, de nuit'),
  },
];

export function HomeSteps() {
  return (
    <section className="bg-[#F1F3EE] py-24 text-[#0B0F0D] sm:py-32">
      <div className="mx-auto max-w-[1380px] px-5 sm:px-8 lg:px-10">
        <h2 className="reveal max-w-3xl font-display text-[clamp(2.2rem,4.8vw,4.2rem)] font-bold leading-[1.02] tracking-[-0.04em]">{t('De l’annonce à la revente, sans tableur.')}</h2>
        <ol className="mt-14 grid gap-10 md:grid-cols-3 md:gap-6">
          {STEPS.map((step) => (
            <li key={step.title} className="reveal group">
              <div className="overflow-hidden rounded-[28px]">
                <SafeImage
                  src={step.image}
                  alt={step.alt}
                  className="aspect-[4/3] w-full object-cover transition-transform duration-700 group-hover:scale-105"
                />
              </div>
              <h3 className="mt-6 font-display text-3xl font-bold tracking-[-0.03em]">
                {step.title}
              </h3>
              <p className="mt-2 max-w-sm text-base leading-relaxed text-[#47524C]">
                {step.text}
              </p>
            </li>
          ))}
        </ol>
      </div>
    </section>
  );
}
