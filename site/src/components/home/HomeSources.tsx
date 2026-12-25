import { SOURCES_BY_COUNTRY } from '../../data/sources';
import { t } from '../../lib/i18n';
import { SectionTitle } from '../ui/SectionTitle';

export function HomeSources() {
  return (
    <section className="bg-[#EFF1EC] py-20 text-[#0B0F0D] sm:py-28">
      <div className="wrap">
        <SectionTitle
          title={t('23 sites d’annonces, une seule recherche.')}
          text={t('Voici où l’application Android va chercher. Chaque annonce s’ouvre sur son site d’origine.')}
        />
        <dl className="reveal mt-12 border-t border-[#0B0F0D]">
          {SOURCES_BY_COUNTRY.map(({ country, sites }) => (
            <div key={country} className="grid gap-1 border-b border-[#0B0F0D]/15 py-5 sm:grid-cols-12 sm:items-baseline sm:gap-10">
              <dt className="font-display text-xl font-semibold sm:col-span-3">{country}</dt>
              <dd className="text-lg leading-relaxed text-[#38423D] sm:col-span-9">{sites.join(', ')}</dd>
            </div>
          ))}
        </dl>
        <p className="mt-6 max-w-3xl text-sm leading-relaxed text-[#5A655F]">
          {t('Flipus n’est lié à aucun de ces sites. Un site peut changer et cesser de répondre : l’application vous montre l’état de chacun. La version web cherche en Belgique et aux Pays-Bas.')}
        </p>
      </div>
    </section>
  );
}
