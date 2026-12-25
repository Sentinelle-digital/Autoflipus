import { t } from '../../lib/i18n';
import { SectionTitle } from '../ui/SectionTitle';

const ROWS = [
  {
    step: t('Chercher'),
    alone: t('Un onglet par site, un site par pays, et tout à refaire demain.'),
    flipus: t('Vous tapez le modèle une fois. Neuf pays répondent au même endroit.'),
  },
  {
    step: t('Trier'),
    alone: t('Des prix à la suite, sans savoir lesquels laissent de la marge.'),
    flipus: t('La marge estimée s’affiche à côté du prix demandé.'),
  },
  {
    step: t('Surveiller'),
    alone: t('Revenir voir chaque jour, et passer après les autres.'),
    flipus: t('Avec Pro, vos recherches continuent sans vous et votre téléphone vous prévient.'),
  },
  {
    step: t('Décider'),
    alone: t('Le transport, les taxes et les réparations découverts après l’achat.'),
    flipus: t('Les frais sont comptés avant. Vous partez avec un prix à ne pas dépasser.'),
  },
];

/** Ce que change Flipus, étape par étape. Les sites consultés ne sont pas nommés ici, par choix commercial. */
export function HomeCompare() {
  return (
    <section className="bg-[#EFF1EC] py-20 text-[#0B0F0D] sm:py-28">
      <div className="wrap">
        <SectionTitle
          title={t('Une seule recherche. Neuf pays.')}
          text={t('Gardez votre temps pour les voitures qui en valent la peine.')}
        />
        <div className="reveal mt-12 border-t border-[#0B0F0D]">
          {ROWS.map((row) => (
            <div key={row.step} className="grid gap-x-10 gap-y-4 border-b border-[#0B0F0D]/15 py-8 lg:grid-cols-12 lg:items-baseline">
              <h3 className="font-display text-2xl font-semibold tracking-[-0.03em] lg:col-span-2">{row.step}</h3>
              <p className="text-base leading-relaxed text-[#5A655F] lg:col-span-4">
                <span className="mb-1 block text-sm font-semibold">{t('Sans Flipus')}</span>
                {row.alone}
              </p>
              <p className="font-display text-xl font-semibold leading-snug tracking-[-0.02em] sm:text-2xl lg:col-span-6">
                <span className="mb-1 block font-sans text-sm font-semibold tracking-normal">{t('Avec Flipus')}</span>
                {row.flipus}
              </p>
            </div>
          ))}
        </div>
        <p className="mt-6 max-w-3xl text-sm leading-relaxed text-[#5A655F]">
          {t('Neuf pays dans l’application Android. La version web cherche en Belgique et aux Pays-Bas, ou dans un autre pays au choix. Flipus est indépendant des sites d’annonces.')}
        </p>
      </div>
    </section>
  );
}
