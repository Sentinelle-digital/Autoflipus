import { services } from '@services';
import { BellPlus, ExternalLink, MapPin, Search, SearchX, SlidersHorizontal, TriangleAlert } from 'lucide-react';
import { useEffect, useMemo, useRef, useState, type FormEvent } from 'react';
import audiBreak from '../assets/audi-break.webp';
import audiSuv from '../assets/audi-suv.webp';
import golf from '../assets/golf.webp';
import { ListingDrawer } from '../components/ListingDrawer';
import { CarPhoto, Empty, Field, Notice, NumberField, Spinner, useAction } from '../components/ui';
import { useSession } from '../lib/context';
import { euro, km, signedEuro } from '../lib/format';
import { t } from '../lib/i18n';
import type { Place } from '../lib/market';
import { recentSearches, rememberSearch } from '../lib/recent';
import { toResults, type Result } from '../lib/results';
import { COUNTRIES, FUELS, GEARBOXES, NO_FILTERS, activeFilters, canAlert, directLinks, type Filters } from '../lib/search';
import { errorCode, errorText } from '../lib/errors';
import type { SearchAnswer } from '../services/types';

const EXAMPLES = [['Volkswagen Golf', golf], ['Audi A6', audiBreak], ['Audi Q8', audiSuv]];
const RADII = [25, 50, 100, 200];
const SORTS = [
  ['found', 'Ordre des sites'], ['margin', 'Meilleure marge'], ['price', 'Prix le plus bas'],
  ['mileage', 'Moins de kilomètres'], ['distance', 'Plus proche'],
] as const;
type Sort = (typeof SORTS)[number][0];

const last = (value: number | undefined | null) => (value ? value : Infinity);

function sorted(results: Result[], sort: Sort): Result[] {
  const key: Record<Exclude<Sort, 'found'>, (result: Result) => number> = {
    margin: (result) => -(result.market?.margin ?? -Infinity),
    price: (result) => last(result.listing.price),
    mileage: (result) => last(result.listing.mileageKm),
    distance: (result) => result.distance ?? Infinity,
  };
  if (sort === 'found') return results;
  const by = key[sort];
  return [...results].sort((a, b) => (by(a) === by(b) ? 0 : by(a) - by(b)));
}

export function SearchPage() {
  const { account, settings, filters, setFilters, wanted, go, entitlement } = useSession();
  const [answer, setAnswer] = useState<SearchAnswer & { filters: Filters }>();
  const [failure, setFailure] = useState<{ text: string; limit: boolean }>();
  const [loading, setLoading] = useState(false);
  const [more, setMore] = useState(false);
  const [sort, setSort] = useState<Sort>('found');
  const [place, setPlace] = useState<Place>();
  const [radius, setRadius] = useState(100);
  const [open, setOpen] = useState<Result>();
  const running = useRef<AbortController>(null);

  const set = (change: Partial<Filters>) => setFilters({ ...filters, ...change });

  async function search(wanted: Filters) {
    if (!wanted.q.trim()) return;
    running.current?.abort();
    const current = new AbortController();
    running.current = current;
    setFilters(wanted);
    rememberSearch(account.uid, wanted);
    setLoading(true);
    setFailure(undefined);
    try {
      const found = await services.search(wanted, current.signal, settings.defaultMarket);
      if (!current.signal.aborted) setAnswer({ ...found, filters: wanted });
    } catch (error) {
      if (current.signal.aborted) return;
      setAnswer(undefined);
      setFailure({ text: errorText(error) ?? '', limit: errorCode(error) === 'daily_searches_reached' });
    } finally {
      if (running.current === current) setLoading(false);
    }
  }

  const latest = useRef(search);
  latest.current = search;
  useEffect(() => {
    if (wanted) void latest.current(wanted);
  }, [wanted]);

  const results = useMemo(() => toResults(answer?.items ?? [], settings.defaultMarket, place, answer?.peers), [answer, settings.defaultMarket, place]);
  const near = place ? results.filter((result) => result.distance !== undefined && result.distance <= radius) : results;
  const unplaced = place ? results.filter((result) => result.distance === undefined).length : 0;
  const shown = sorted(near, sort);
  const hidden = answer ? answer.total - answer.items.length : 0;

  return (
    <>
      <h1 className="mb-5 text-3xl font-semibold md:text-4xl">{t('Trouve ta prochaine voiture')}</h1>
      <form
        role="search"
        className="panel p-3 md:p-4"
        onSubmit={(event: FormEvent) => {
          event.preventDefault();
          void search(filters);
        }}
      >
        <div className="flex gap-2">
          <div className="relative flex-1">
            <Search className="pointer-events-none absolute top-1/2 left-4 size-5 -translate-y-1/2 text-muted" aria-hidden />
            <input
              type="search" enterKeyHint="search" aria-label={t('Marque et modèle')} placeholder={t('Marque et modèle')} maxLength={120}
              className="field min-h-13! pl-12!" value={filters.q} onChange={(event) => set({ q: event.target.value })}
            />
          </div>
          <button type="submit" className="btn btn-main min-h-13! max-sm:size-13 max-sm:p-0" disabled={!filters.q.trim()} aria-label={t('Chercher')}>
            {loading ? <Spinner /> : <Search className="size-5 sm:hidden" aria-hidden />}
            <span className="max-sm:hidden">{t('Chercher')}</span>
          </button>
        </div>
        <div className="mt-3 flex flex-wrap gap-2">
          <select className="chip bg-obsidian" aria-label={t('Pays')} value={filters.country} onChange={(event) => set({ country: event.target.value as Filters['country'] })}>
            {COUNTRIES.map(([country, label]) => <option key={country} value={country}>{t(label)}</option>)}
          </select>
          <button type="button" className="chip" aria-expanded={more} aria-pressed={activeFilters(filters) > 0} onClick={() => setMore(!more)}>
            <SlidersHorizontal className="size-4" aria-hidden />
            {t('Filtres')}{activeFilters(filters) > 0 && ` (${activeFilters(filters)})`}
          </button>
        </div>
        {more && (
          <div className="mt-4 grid grid-cols-2 gap-3 border-t border-line pt-4 md:grid-cols-3">
            <NumberField live label={t('Prix min.')} unit="€" value={filters.minPrice} onSave={(minPrice) => set({ minPrice })} />
            <NumberField live label={t('Prix max.')} unit="€" value={filters.maxPrice} onSave={(maxPrice) => set({ maxPrice })} />
            <NumberField live plain label={t('Année min.')} value={filters.minYear} onSave={(minYear) => set({ minYear })} />
            <NumberField live label={t('Kilomètres max.')} value={filters.maxMileage} onSave={(maxMileage) => set({ maxMileage })} />
            <Choice label={t('Carburant')} value={filters.fuel} options={FUELS} onChange={(fuel) => set({ fuel })} />
            <Choice label={t('Boîte')} value={filters.gearbox} options={GEARBOXES} onChange={(gearbox) => set({ gearbox })} />
            {activeFilters(filters) > 0 && (
              <button type="button" className="col-span-full justify-self-start py-1 font-semibold text-mist underline hover:text-ivory" onClick={() => setFilters({ ...NO_FILTERS, q: filters.q, country: filters.country })}>
                {t('Effacer les filtres')}
              </button>
            )}
          </div>
        )}
      </form>

      {failure && (
        <div className="mt-5 space-y-3">
          <Notice tone="error">{failure.text}</Notice>
          {failure.limit && <button type="button" className="btn btn-main" onClick={() => go('/compte')}>{t('Voir les forfaits')}</button>}
        </div>
      )}

      {!answer && !loading && !failure && (
        <Ideas uid={account.uid} onPick={(picked) => void search(picked)} />
      )}

      {loading && (
        <div className="mt-6" role="status">
          <p className="mb-4 text-mist">{t('Je regarde les sites, ça peut prendre 20 secondes…')}</p>
          <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
            {[0, 1, 2, 3, 4, 5].map((i) => <div key={i} className="panel h-72 animate-pulse" />)}
          </div>
        </div>
      )}

      {answer && !loading && (
        <section className="mt-6" aria-label={t('Résultats')}>
          <div className="mb-4 flex flex-wrap items-center gap-2">
            <h2 className="mr-auto text-xl font-bold" aria-live="polite">
              {shown.length === 1 ? t('1 annonce') : t('{count} annonces', { count: shown.length })}
            </h2>
            <NearMe place={place} setPlace={(next) => {
              setPlace(next);
              setSort(next ? 'distance' : 'found');
            }} />
            {place && (
              <select className="chip bg-obsidian" aria-label={t('Rayon')} value={radius} onChange={(event) => setRadius(Number(event.target.value))}>
                {RADII.map((value) => <option key={value} value={value}>{value} km</option>)}
              </select>
            )}
            <select className="chip bg-obsidian" aria-label={t('Trier')} value={sort} onChange={(event) => setSort(event.target.value as Sort)}>
              {SORTS.filter(([value]) => value !== 'distance' || place).map(([value, label]) => <option key={value} value={value}>{t(label)}</option>)}
            </select>
            {canAlert(answer.filters) && <CreateAlert key={JSON.stringify(answer.filters)} filters={answer.filters} />}
          </div>
          <Sources answer={answer} />
          {shown.length ? (
            <ul className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
              {shown.map((result, i) => (
                <li key={result.listing.id} className="rise" style={{ animationDelay: `${Math.min(i, 8) * 35}ms` }}>
                  <ListingCard result={result} onOpen={() => setOpen(result)} />
                </li>
              ))}
            </ul>
          ) : (
            <Empty
              icon={<SearchX className="size-6" />}
              title={t('Aucune annonce ici')}
              text={place && results.length ? t('Agrandis le rayon pour en voir plus.') : t('Essaie avec moins de filtres, ou regarde directement sur les sites ci-dessous.')}
            />
          )}
          {unplaced > 0 && <p className="mt-4 text-sm text-muted">{t('{count} annonces sans adresse précise ne sont pas affichées.', { count: unplaced })}</p>}
          {hidden > 0 && entitlement.plan === 'FREE' && (
            <div className="panel mt-6 flex flex-wrap items-center justify-between gap-4 p-5">
              <p className="font-semibold">{t('{count} autres annonces avec le forfait Pro', { count: hidden })}</p>
              <button type="button" className="btn btn-main" onClick={() => go('/compte')}>{t('Voir les forfaits')}</button>
            </div>
          )}
          <DirectLinks filters={answer.filters} />
        </section>
      )}
      {failure && filters.q.trim() && <DirectLinks filters={filters} />}

      {open && <ListingDrawer result={open} onClose={() => setOpen(undefined)} />}
    </>
  );
}

function Ideas({ uid, onPick }: { uid: string; onPick: (filters: Filters) => void }) {
  const [recent] = useState(() => recentSearches(uid));
  return (
    <div className="mt-10 space-y-10">
      {recent.length > 0 && (
        <section>
          <h2 className="mb-3 text-xl font-semibold">{t('Tes dernières recherches')}</h2>
          <ul className="panel divide-y divide-line">
            {recent.map((filters) => (
              <li key={filters.q}>
                <button type="button" onClick={() => onPick(filters)} className="flex w-full items-center gap-4 px-5 py-3.5 text-left hover:bg-white/4">
                  <Search className="size-4 shrink-0 text-muted" aria-hidden />
                  <span className="min-w-0 flex-1 truncate font-medium">{filters.q}</span>
                  <span className="shrink-0 text-sm text-mist">
                    {[t(COUNTRIES.find(([code]) => code === filters.country)?.[1] ?? 'Belgique + Pays-Bas'), filters.maxPrice && t('jusqu’à {price}', { price: euro(filters.maxPrice) })].filter(Boolean).join(' · ')}
                  </span>
                </button>
              </li>
            ))}
          </ul>
        </section>
      )}
      <section>
        <h2 className="mb-3 text-xl font-semibold">{t('Par exemple')}</h2>
        <ul className="grid gap-4 sm:grid-cols-3">
          {EXAMPLES.map(([q, photo]) => (
            <li key={q}>
              <button type="button" onClick={() => onPick({ ...NO_FILTERS, q })} className="group relative block w-full overflow-hidden rounded-[0.875rem] border border-line text-left">
                <img src={photo} alt="" width={900} height={672} loading="lazy" className="aspect-[16/10] w-full object-cover transition-transform duration-500 group-hover:scale-[1.03] sm:aspect-[4/5] lg:aspect-[4/3]" />
                <span className="shade-soft absolute inset-0" />
                <span className="absolute inset-x-5 bottom-4 font-display text-xl font-semibold">{q}</span>
              </button>
            </li>
          ))}
        </ul>
      </section>
    </div>
  );
}

function Choice({ label, value, options, onChange }: { label: string; value: string; options: string[]; onChange: (value: string) => void }) {
  return (
    <Field label={label}>
      {(id) => (
        <select id={id} className="field" value={value} onChange={(event) => onChange(event.target.value)}>
          <option value="">{t('Peu importe')}</option>
          {options.map((option) => <option key={option} value={option}>{t(option)}</option>)}
        </select>
      )}
    </Field>
  );
}

function NearMe({ place, setPlace }: { place?: Place; setPlace: (place?: Place) => void }) {
  const [state, setState] = useState<'idle' | 'asking' | 'refused'>('idle');
  const ask = () => {
    if (place) return setPlace(undefined);
    setState('asking');
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => {
        setState('idle');
        setPlace({ lat: coords.latitude, lon: coords.longitude });
      },
      () => setState('refused'),
      { timeout: 10_000, maximumAge: 600_000 },
    );
  };
  return (
    <>
      <button type="button" className="chip" aria-pressed={!!place} disabled={state === 'asking'} onClick={ask}>
        <MapPin className="size-4" aria-hidden />
        {state === 'asking' ? t('Localisation…') : t('Près de moi')}
      </button>
      {state === 'refused' && !place && <span role="alert" className="text-sm text-amber">{t('Position indisponible. Autorise-la dans ton navigateur.')}</span>}
    </>
  );
}

function CreateAlert({ filters }: { filters: Filters }) {
  const [done, setDone] = useState(false);
  const { busy, error, run } = useAction();
  return (
    <>
      <button
        type="button" className="btn btn-main min-h-10! px-4!" disabled={busy || done}
        onClick={async () => {
          const name = filters.maxPrice ? t('{search} jusqu’à {price}', { search: filters.q.trim(), price: euro(filters.maxPrice) }) : filters.q.trim();
          setDone(await run(() => services.createAlert(filters, name)));
        }}
      >
        <BellPlus className="size-4" aria-hidden />
        {done ? t('Alerte créée') : t('M’alerter')}
      </button>
      {error && <div className="w-full"><Notice tone="error">{error}</Notice></div>}
    </>
  );
}

function Sources({ answer }: { answer: SearchAnswer }) {
  const missing = answer.sources.filter((source) => source.status !== 'ok').map((source) => source.label);
  const left = answer.searches_left;
  if (!missing.length && left == null) return null;
  return (
    <p className="mb-4 text-sm text-muted">
      {missing.length > 0 && t('Pas de réponse cette fois de : {sites}.', { sites: missing.join(', ') })}{' '}
      {left != null && (left === 1 ? t('Il te reste 1 recherche aujourd’hui.') : t('Il te reste {count} recherches aujourd’hui.', { count: left }))}
    </p>
  );
}

function ListingCard({ result: { listing, market, warnings: signs, distance }, onOpen }: { result: Result; onOpen: () => void }) {
  return (
    <button type="button" onClick={onOpen} className="panel group flex h-full w-full flex-col overflow-hidden text-left transition-colors hover:border-white/25">
      <div className="relative w-full">
        <CarPhoto url={listing.imageUrl} className="aspect-[16/10] w-full" />
        <span className="absolute top-3 left-3 rounded-md bg-obsidian/85 px-2.5 py-1 text-sm font-medium">{listing.sourceLabel}</span>
        {signs.length > 0 && (
          <span className="absolute top-3 right-3 flex items-center gap-1 rounded-md bg-coral px-2.5 py-1 text-sm font-semibold text-obsidian">
            <TriangleAlert className="size-3.5" aria-hidden />{t('À vérifier')}
          </span>
        )}
      </div>
      <div className="flex w-full flex-1 flex-col p-4">
        <h3 className="line-clamp-2 font-semibold">{listing.title}</h3>
        <p className="mt-1 text-sm text-mist">
          {[listing.year || undefined, listing.mileageKm ? km(listing.mileageKm) : undefined, listing.fuel && t(listing.fuel), listing.gearbox && t(listing.gearbox)].filter(Boolean).join(' · ')}
        </p>
        <p className="mt-1 text-sm text-muted">
          {[listing.location, listing.country, distance !== undefined && t('à {km} km', { km: Math.round(distance) })].filter(Boolean).join(' · ')}
        </p>
        <div className="mt-auto flex items-end justify-between gap-3 pt-4">
          <span className="font-display text-2xl font-semibold tabular-nums">{listing.price ? euro(listing.price) : t('Prix à demander')}</span>
          {market && (
            <span className={`text-right text-sm leading-tight font-bold tabular-nums ${market.margin > 0 ? 'text-mojito' : 'text-muted'}`}>
              {signedEuro(market.margin)}<br /><span className="font-medium">{t('marge possible')}</span>
            </span>
          )}
        </div>
      </div>
    </button>
  );
}

function DirectLinks({ filters }: { filters: Filters }) {
  return (
    <div className="mt-8 border-t border-line pt-6">
      <h2 className="font-bold">{t('Chercher aussi sur')}</h2>
      <div className="mt-3 flex flex-wrap gap-2">
        {directLinks(filters).map(({ label, url }) => (
          <a key={label} href={url} target="_blank" rel="noreferrer" className="chip">{label}<ExternalLink className="size-4" aria-hidden /></a>
        ))}
      </div>
    </div>
  );
}
