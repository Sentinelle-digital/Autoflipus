import { useState } from 'react';
import { WEB_APP_URL } from '../../data/webApp';
import { LANG, t } from '../../lib/i18n';
import { SectionTitle } from '../ui/SectionTitle';
import { TextTabs } from '../ui/TextTabs';

type Screen = 'accueil' | 'stock';

const TABS: { key: Screen; label: string }[] = [
  { key: 'accueil', label: t('Tableau de bord') },
  { key: 'stock', label: t('Stock') },
];

const ALT: Record<Screen, string> = {
  accueil: t('Tableau de bord Flipus : meilleure marge à saisir, choses à faire et argent investi'),
  stock: t('Stock Flipus : photos des voitures, étape et marge de chacune'),
};

/** Vrais écrans de app.flipus.be, remplis avec des voitures d'exemple. */
export function HomeWeb() {
  const [screen, setScreen] = useState<Screen>('accueil');
  const file = `/ecrans/${screen}-${LANG}`;

  return (
    <section className="bg-[#070908] py-20 sm:py-28">
      <div className="wrap">
        <SectionTitle
          title={t('Vos affaires d’un coup d’œil.')}
          text={t('La meilleure marge à saisir, ce qu’il reste à faire et l’argent investi. Sur ordinateur, iPhone ou Android, avec le même compte.')}
        />
        <TextTabs label={t('Choisir un écran')} tabs={TABS} active={screen} onChange={setScreen} className="reveal mt-10" />
        <div className="reveal mx-auto mt-8 max-w-[22rem] overflow-hidden rounded-[14px] border border-white/14 sm:max-w-none">
          <picture key={screen}>
            <source media="(min-width: 40rem)" srcSet={`${file}-d.webp`} width={1800} height={1125} />
            <img src={`${file}-m.webp`} alt={ALT[screen]} width={720} height={1558} loading="lazy" className="fade-in h-auto w-full" />
          </picture>
        </div>
        <div className="mt-8 flex flex-wrap items-center justify-between gap-x-8 gap-y-4">
          <a href={WEB_APP_URL} className="btn-ghost">{t('Ouvrir la version web')}</a>
          <p className="text-sm text-[#8F9A94]">{t('Écrans réels, voitures et montants donnés en exemple.')}</p>
        </div>
      </div>
    </section>
  );
}
