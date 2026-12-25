import { useState } from 'react';
import { DEMO_LISTINGS } from '../../data/features';
import { formatEuro, formatNumber } from '../../lib/format';
import { t } from '../../lib/i18n';
import { SafeImage } from '../ui/SafeImage';
import { SectionTitle } from '../ui/SectionTitle';

const SCENARIOS = [
  { label: t('Prudent'), factor: 0.96 },
  { label: t('Réaliste'), factor: 1 },
  { label: t('Ambitieux'), factor: 1.035 },
];

const SIGNAL_LABEL = { ok: t('En ordre'), check: t('À contrôler'), warn: t('À confirmer') };

const moneyColor = (value: number) => (value > 0 ? 'text-[#3FE0A3]' : 'text-[#FF8A7A]');

/** Le dossier complet d'une voiture : comptes, scénarios et points à vérifier. */
export function HomeFile() {
  const [index, setIndex] = useState(0);
  const car = DEMO_LISTINGS[index];
  const [price, setPrice] = useState(car.askPrice);

  const fees = car.estimatedImportFees + car.estimatedPrepFees;
  const cost = price + fees;
  const margin = car.estimatedResale - cost;
  const verdict =
    margin <= 0
      ? t('À ce prix, vous perdez de l’argent.')
      : margin / cost < 0.06
        ? t('Marge serrée. Négociez encore.')
        : t('Belle marge à ce prix.');

  const select = (i: number) => {
    setIndex(i);
    setPrice(DEMO_LISTINGS[i].askPrice);
  };

  const ledger: [string, number][] = [
    [t('Prix d’achat'), price],
    [t('Transport et import'), car.estimatedImportFees],
    [t('Préparation'), car.estimatedPrepFees],
    [t('Coût total'), cost],
    [t('Revente estimée'), car.estimatedResale],
  ];

  return (
    <section className="bg-[#070908] py-20 sm:py-28">
      <div className="wrap">
        <SectionTitle
          title={t('Chaque voiture a son dossier.')}
          text={t('Déplacez le prix d’achat : les comptes, les scénarios et le verdict se mettent à jour.')}
        />

        <div className="reveal tab-row mt-10 flex gap-7 overflow-x-auto overflow-y-hidden border-b border-white/9" role="group" aria-label={t('Choisir une voiture')}>
          {DEMO_LISTINGS.map((l, i) => (
            <button
              key={l.id}
              type="button"
              aria-pressed={i === index}
              onClick={() => select(i)}
              className={`min-h-[52px] shrink-0 border-b-2 text-base font-semibold transition-colors ${
                i === index ? 'border-white text-white' : 'border-transparent text-[#8F9A94] hover:text-white'
              }`}
            >
              {l.brand} {l.model}
            </button>
          ))}
        </div>

        <div className="reveal mt-8 grid gap-8 lg:grid-cols-12 lg:gap-0">
          <div className="lg:col-span-4 lg:pr-10">
            <div className="overflow-hidden rounded-[14px]">
              <SafeImage
                key={car.id}
                src={car.image}
                alt={car.imageAlt}
                className="fade-in aspect-[4/3] w-full object-cover"
              />
            </div>
            <h3 className="mt-6 font-display text-2xl font-semibold text-white">{car.title}</h3>
            <dl className="mt-4 grid grid-cols-2 gap-x-6 text-base">
              {[
                [t('Année'), String(car.year)],
                [t('Kilométrage'), `${formatNumber(car.mileageKm)} km`],
                [t('Carburant'), car.fuel],
                [t('Boîte'), car.transmission],
                [t('Puissance'), `${car.powerHp} ${t('ch')}`],
                [t('Lieu'), car.city],
              ].map(([label, value]) => (
                <div key={label} className="border-t border-white/9 py-3">
                  <dt className="text-sm text-[#8F9A94]">{label}</dt>
                  <dd className="text-white">{value}</dd>
                </div>
              ))}
            </dl>
          </div>

          <div className="lg:col-span-4 lg:border-l lg:border-white/9 lg:px-10">
            <p className="text-base text-[#B2BBB6]">{t('Il vous reste')}</p>
            <p
              aria-live="polite"
              className={`mt-1 font-display text-[clamp(3rem,4.6vw,4.2rem)] font-semibold leading-none tracking-[-0.05em] tabular-nums ${moneyColor(margin)}`}
            >
              {formatEuro(margin)}
            </p>
            <p className="mt-3 text-lg text-white">{verdict}</p>

            <label htmlFor="home-price" className="mt-8 block text-base text-[#B2BBB6]">
              {t('Faites varier le prix d’achat')}
            </label>
            <input
              id="home-price"
              type="range"
              className="af-range mt-4"
              min={Math.round((car.askPrice * 0.85) / 100) * 100}
              max={Math.round((car.askPrice * 1.2) / 100) * 100}
              step={100}
              value={price}
              onChange={(e) => setPrice(Number(e.target.value))}
            />

            <dl className="mt-7 text-base">
              {ledger.map(([label, value], i) => (
                <div
                  key={label}
                  className={`flex justify-between gap-4 border-t border-white/9 py-3 ${i === 3 ? 'font-semibold text-white' : 'text-[#B2BBB6]'}`}
                >
                  <dt>{label}</dt>
                  <dd className="tabular-nums text-white">{formatEuro(value)}</dd>
                </div>
              ))}
            </dl>
          </div>

          <div className="lg:col-span-4 lg:border-l lg:border-white/9 lg:pl-10">
            <h3 className="text-base font-semibold text-white">{t('Selon la revente')}</h3>
            <dl className="mt-3 grid grid-cols-3 border-y border-white/9">
              {SCENARIOS.map((s) => {
                const result = Math.round((car.estimatedResale * s.factor) / 50) * 50 - cost;
                return (
                  <div key={s.label} className="py-4">
                    <dt className="text-sm text-[#8F9A94]">{s.label}</dt>
                    <dd className={`mt-1 font-display text-lg font-semibold tabular-nums ${moneyColor(result)}`}>
                      {formatEuro(result)}
                    </dd>
                  </div>
                );
              })}
            </dl>

            <h3 className="mt-8 text-base font-semibold text-white">{t('Avant de payer')}</h3>
            <ul className="mt-3">
              {car.signals.map((signal) => (
                <li key={signal.label} className="border-t border-white/9 py-3.5">
                  <p className="flex items-baseline justify-between gap-4 text-base">
                    <span className="text-white">{signal.label}</span>
                    <span className={`shrink-0 text-sm ${signal.level === 'warn' ? 'text-[#FFB4A8]' : 'text-[#B2BBB6]'}`}>
                      {SIGNAL_LABEL[signal.level]}
                    </span>
                  </p>
                  <p className="mt-1 text-sm leading-relaxed text-[#8F9A94]">{signal.detail}</p>
                </li>
              ))}
            </ul>
          </div>
        </div>
        <p className="mt-8 text-sm text-[#8F9A94]">{t('Voitures et montants donnés en exemple.')}</p>
      </div>
    </section>
  );
}
