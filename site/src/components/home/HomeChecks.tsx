import { t } from '../../lib/i18n';
import { SectionTitle } from '../ui/SectionTitle';

const PLATE_ROWS = [
  [t('Kilométrage'), t('Logique')],
  [t('Contrôle technique'), t('Valable')],
  [t('Rappel du constructeur'), t('À réparer')],
  [t('Importée ou exportée'), t('Non')],
  [t('Ancien taxi'), t('Non')],
];

const WARNINGS = [
  { quote: t('« Versez un acompte, j’ai quatre autres acheteurs. »'), text: t('L’urgence sert à vous faire payer avant la visite.') },
  { quote: t('« Je suis à l’étranger, un transporteur vous la livre. »'), text: t('Pas de visite, pas de paiement.') },
  { quote: t('« Les papiers suivent par la poste. »'), text: t('Demandez à voir les originaux avant de payer.') },
];

export function HomeChecks() {
  return (
    <section className="bg-[#070908] py-20 sm:py-28">
      <div className="wrap">
        <SectionTitle
          title={t('Doutez avant de payer, pas après.')}
          text={t('Le radar signale ce qui cloche. La visite et les papiers restent votre meilleure garantie.')}
        />
        <div className="mt-12 grid gap-12 lg:grid-cols-2 lg:gap-16">
          <div className="reveal">
            <h3 className="font-display text-2xl font-semibold text-white">{t('Les phrases qui doivent vous arrêter')}</h3>
            <ul className="mt-6">
              {WARNINGS.map((w) => (
                <li key={w.quote} className="border-t border-white/9 py-6">
                  <p className="font-display text-xl font-medium leading-snug text-white">{w.quote}</p>
                  <p className="mt-2 text-base text-[#B2BBB6]">{w.text}</p>
                </li>
              ))}
            </ul>
          </div>
          <div className="reveal rounded-[14px] border border-white/9 bg-[#0C0F0D] p-6 sm:p-9">
            <h3 className="font-display text-2xl font-semibold text-white">{t('Une plaque néerlandaise se vérifie en quelques secondes')}</h3>
            <p className="mt-3 text-base leading-relaxed text-[#B2BBB6]">{t('Recopiez la plaque dans l’application : Flipus interroge le registre officiel néerlandais (RDW). C’est gratuit.')}</p>
            <p
              aria-hidden="true"
              className="mt-7 inline-flex overflow-hidden rounded-[6px] bg-[#F2BE22] font-display text-3xl font-bold tracking-[0.05em] text-[#0B0F0D]"
            >
              <span className="grid place-items-end bg-[#1F4FB5] px-1.5 pb-1 font-sans text-xs text-white">NL</span>
              <span className="px-4 py-1.5">AB-123-C</span>
            </p>
            <dl className="mt-6 text-base">
              {PLATE_ROWS.map(([label, value]) => (
                <div key={label} className="flex justify-between gap-4 border-t border-white/9 py-3">
                  <dt className="text-[#B2BBB6]">{label}</dt>
                  <dd className="text-white">{value}</dd>
                </div>
              ))}
            </dl>
            <p className="mt-3 text-sm text-[#8F9A94]">{t('Résultat donné en exemple.')}</p>
          </div>
        </div>
      </div>
    </section>
  );
}
