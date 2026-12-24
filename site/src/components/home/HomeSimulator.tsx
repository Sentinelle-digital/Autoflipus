import { LOCALE, t } from '../../lib/i18n';
import { useState } from 'react';
import { DEMO_LISTINGS } from '../../data/features';
import { formatEuro } from '../../lib/format';
import { SafeImage } from '../ui/SafeImage';

export function HomeSimulator() {
  const [index, setIndex] = useState(1);
  const car = DEMO_LISTINGS[index];
  const [price, setPrice] = useState(car.askPrice);

  const fees = car.estimatedImportFees + car.estimatedPrepFees;
  const margin = car.estimatedResale - price - fees;
  const rate = margin / (price + fees);
  const verdict =
    margin <= 0
      ? t('À ce prix, vous perdez de l’argent.')
      : rate < 0.06
        ? t('Marge serrée. Négociez encore.')
        : t('Belle marge à ce prix.');

  const select = (i: number) => {
    setIndex(i);
    setPrice(DEMO_LISTINGS[i].askPrice);
  };

  return (
    <section className="bg-[#070908] py-24 sm:py-32">
      <div className="mx-auto max-w-[1380px] px-5 sm:px-8 lg:px-10">
        <h2 className="reveal max-w-3xl font-display text-[clamp(2.2rem,4.8vw,4.2rem)] font-bold leading-[1.02] tracking-[-0.04em] text-white">{t('Bougez le prix. Voyez la marge.')}</h2>

        <div className="reveal mt-14 grid overflow-hidden rounded-[32px] bg-[#111815] lg:grid-cols-2">
          <div className="relative min-h-[300px] sm:min-h-[420px]">
            <SafeImage
              key={car.id}
              src={car.image}
              alt={car.imageAlt}
              className="fade-in absolute inset-0 h-full w-full object-cover"
            />
            <div
              aria-hidden="true"
              className="absolute inset-0 bg-gradient-to-t from-[#070908]/85 via-transparent to-transparent"
            />
            <div className="absolute inset-x-6 bottom-6 sm:inset-x-8 sm:bottom-8">
              <p className="font-display text-2xl font-bold tracking-[-0.02em] text-white">
                {car.title}
              </p>
              <p className="mt-1 text-sm text-[#D5DCD8]">
                {car.year}, {new Intl.NumberFormat(LOCALE).format(car.mileageKm)}{t(' km, ')}{car.city}
              </p>
            </div>
          </div>

          <div className="flex flex-col p-6 sm:p-10 lg:p-12">
            <div className="flex flex-wrap gap-2" role="group" aria-label={t('Choisir une voiture')}>
              {DEMO_LISTINGS.map((l, i) => (
                <button
                  key={l.id}
                  type="button"
                  aria-pressed={i === index}
                  onClick={() => select(i)}
                  className={`h-11 rounded-full px-5 text-sm font-semibold transition-colors ${
                    i === index
                      ? 'bg-white text-[#0B0F0D]'
                      : 'bg-white/8 text-[#D5DCD8] hover:bg-white/14'
                  }`}
                >
                  {l.brand} {l.model}
                </button>
              ))}
            </div>

            <p className="mt-10 text-base text-[#B2BBB6]">{t('Il vous reste')}</p>
            <p
              aria-live="polite"
              className={`font-display text-[clamp(3.2rem,7vw,5.6rem)] font-bold leading-none tracking-[-0.05em] tabular-nums transition-colors ${
                margin > 0 ? 'text-[#3FE0A3]' : 'text-[#FF8A7A]'
              }`}
            >
              {formatEuro(margin)}
            </p>
            <p className="mt-3 text-lg font-medium text-white">{verdict}</p>

            <div className="mt-10">
              <div className="mb-4 flex items-baseline justify-between gap-4">
                <label htmlFor="home-price" className="text-base text-[#B2BBB6]">{t('Prix d’achat')}</label>
                <span className="font-display text-xl font-bold tabular-nums text-white">
                  {formatEuro(price)}
                </span>
              </div>
              <input
                id="home-price"
                type="range"
                className="af-range"
                min={Math.round((car.askPrice * 0.85) / 100) * 100}
                max={Math.round((car.askPrice * 1.2) / 100) * 100}
                step={100}
                value={price}
                onChange={(e) => setPrice(Number(e.target.value))}
              />
            </div>

            <dl className="mt-10 grid grid-cols-2 gap-6 border-t border-white/10 pt-6">
              <div>
                <dt className="text-sm text-[#B2BBB6]">{t('Revente estimée')}</dt>
                <dd className="mt-1 font-display text-lg font-bold tabular-nums text-white">
                  {formatEuro(car.estimatedResale)}
                </dd>
              </div>
              <div>
                <dt className="text-sm text-[#B2BBB6]">{t('Import et préparation')}</dt>
                <dd className="mt-1 font-display text-lg font-bold tabular-nums text-white">
                  {formatEuro(fees)}
                </dd>
              </div>
            </dl>
            <p className="mt-6 text-sm text-[#8F9A94]">{t('Voitures et montants donnés en exemple.')}</p>
          </div>
        </div>
      </div>
    </section>
  );
}
