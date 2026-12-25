import { services } from '@services';
import { ArrowRight, ArrowUpRight, IdCard, Plus, RefreshCw, Search } from 'lucide-react';
import { useEffect, useMemo, useState, type FormEvent, type ReactNode } from 'react';
import studio from '../assets/studio.webp';
import { ListingDrawer } from '../components/ListingDrawer';
import { VehicleDrawer } from '../components/VehicleDrawer';
import { CarPhoto, Notice, Spinner } from '../components/ui';
import { byMargin, groupOf, marginOf, reachable, tasks, totals, type Car } from '../lib/cars';
import { useSession } from '../lib/context';
import { errorText } from '../lib/errors';
import { euro, formatDate, km, safeUrl, signedEuro } from '../lib/format';
import { t } from '../lib/i18n';
import { recentSearches } from '../lib/recent';
import { bestFirst, toResults, type Result } from '../lib/results';
import { NO_FILTERS, type Filters } from '../lib/search';
import { STATUSES, STATUS_LABELS, vehicleTitle, type CrmStatus } from '../lib/vehicle';
import type { Alert, AlertEvent, SearchAnswer } from '../services/types';

export function DashboardPage() {
  const { account, settings, cars, stockError, startSearch } = useSession();
  const [openId, setOpenId] = useState<string>();
  const [q, setQ] = useState('');
  const open = cars?.find((car) => car.vehicle.id === openId);
  const name = (settings.displayName || account.name).trim().split(/\s+/)[0];

  return (
    <>
      <header className="mb-6 flex flex-wrap items-center justify-between gap-x-8 gap-y-4">
        <h1 className="text-3xl font-semibold md:text-4xl">{name ? t('Bonjour {name}', { name }) : t('Bonjour')}</h1>
        <form
          role="search" className="flex w-full gap-2 md:w-[27rem]"
          onSubmit={(event: FormEvent) => {
            event.preventDefault();
            if (q.trim()) startSearch({ ...NO_FILTERS, q });
          }}
        >
          <input type="search" enterKeyHint="search" className="field" maxLength={120} aria-label={t('Marque et modèle')} placeholder={t('Marque et modèle')} value={q} onChange={(event) => setQ(event.target.value)} />
          <button type="submit" className="btn btn-main px-4!" aria-label={t('Chercher')}><Search className="size-5" aria-hidden /></button>
        </form>
      </header>

      {stockError && <div className="mb-6"><Notice tone="error">{t('Ton stock ne se charge pas. Recharge la page.')}</Notice></div>}
      {!cars && !stockError && <div className="grid h-80 place-items-center text-mist" role="status" aria-label={t('Chargement')}><Spinner /></div>}
      {cars && (cars.length ? <Overview cars={cars} onOpen={setOpenId} /> : <Start />)}
      {(cars || stockError) && <Market cars={cars ?? []} />}
      <div className="mt-12 grid grid-cols-1 gap-x-10 gap-y-12 xl:grid-cols-[1.35fr_1fr]">
        {!!cars?.length && <Margins cars={cars} onOpen={setOpenId} />}
        <Watch />
      </div>
      {open && <VehicleDrawer car={open} onClose={() => setOpenId(undefined)} />}
    </>
  );
}

function Section({ title, action, children, className = '' }: { title: string; action?: ReactNode; children: ReactNode; className?: string }) {
  return (
    <section className={`min-w-0 ${className}`}>
      <div className="mb-4 flex min-h-11 items-center justify-between gap-4">
        <h2 className="text-xl font-semibold md:text-2xl">{title}</h2>
        {action}
      </div>
      {children}
    </section>
  );
}

function More({ label, onClick }: { label: string; onClick: () => void }) {
  return <button type="button" onClick={onClick} className="flex shrink-0 items-center gap-1.5 py-2 text-mist hover:text-ivory">{label}<ArrowRight className="size-4" aria-hidden /></button>;
}

function Overview({ cars, onOpen }: { cars: Car[]; onOpen: (id: string) => void }) {
  const figures = totals(cars);
  const wanted = cars.filter((car) => groupOf(car.vehicle.crmStatus) === 'À acheter').sort(byMargin);
  const best = wanted.find(reachable) ?? wanted[0] ?? [...cars].sort(byMargin)[0];
  return (
    <>
      <div className="grid grid-cols-1 gap-4 xl:grid-cols-[1.75fr_1fr]">
        <Hero car={best} wanted={!!wanted.length} onOpen={() => onOpen(best.vehicle.id)} />
        <Todo cars={cars} onOpen={onOpen} />
      </div>
      <dl className="panel mt-4 grid grid-cols-2 lg:grid-cols-4 lg:divide-x lg:divide-line">
        <Figure label={t('Marge possible')} value={signedEuro(figures.possible)} note={figures.wanted === 1 ? t('sur 1 voiture, au prix d’achat visé') : t('sur {count} voitures, au prix d’achat visé', { count: figures.wanted })} />
        <Figure label={t('Budget nécessaire')} value={euro(figures.budget)} note={t('achat et frais compris')} />
        <Figure label={t('Argent investi')} value={euro(figures.invested)} note={figures.owned === 1 ? t('1 voiture en stock') : t('{count} voitures en stock', { count: figures.owned })} />
        <Figure label={t('Marge gagnée')} value={signedEuro(figures.earned)} note={figures.sold === 1 ? t('1 voiture vendue') : t('{count} voitures vendues', { count: figures.sold })} accent={figures.earned > 0} />
      </dl>
      <Pipeline cars={cars} />
    </>
  );
}

function Figure({ label, value, note, accent }: { label: string; value: string; note: string; accent?: boolean }) {
  return (
    <div className="p-4 md:p-6">
      <dt className="text-sm text-mist">{label}</dt>
      <dd className={`mt-1 font-display text-2xl font-semibold md:text-3xl ${accent ? 'text-mojito' : ''}`}>{value}</dd>
      <dd className="mt-1 text-sm text-muted">{note}</dd>
    </div>
  );
}

function Hero({ car, wanted, onOpen }: { car: Car; wanted: boolean; onOpen: () => void }) {
  const { vehicle, report: figures } = car;
  const url = safeUrl(vehicle.listingUrl);
  return (
    <article className="relative isolate flex min-h-[27rem] flex-col justify-end overflow-hidden rounded-[0.875rem] border border-line md:min-h-[30rem]">
      <CarPhoto large url={vehicle.imageUrl} className="absolute! inset-0 -z-10 size-full" />
      <div className="shade absolute inset-0 -z-10" />
      <div className="p-5 md:p-8">
        <p className="text-ivory/85">{wanted ? t('Ta plus belle marge à saisir') : t('Ta plus belle marge')}</p>
        <h2 className="mt-1 line-clamp-2 max-w-2xl pb-1 text-2xl font-semibold md:text-4xl">{vehicleTitle(vehicle)}</h2>
        <p className="mt-2 text-mist">{[vehicle.year, km(vehicle.mileageKm), vehicle.location].filter(Boolean).join(' · ')}</p>
        <div className="mt-5 flex flex-wrap items-end justify-between gap-5">
          <dl className="grid grid-cols-2 items-end gap-x-6 gap-y-3 sm:flex md:gap-8">
            {wanted && <Step label={t('Prix demandé')} value={euro(vehicle.askingPrice)} />}
            <Step label={wanted ? t('Coût visé, frais compris') : t('Coût total')} value={euro(figures.total)} />
            <Step label={figures.sold !== undefined ? t('Vendue à') : t('Revente visée')} value={euro(figures.sold !== undefined ? vehicle.salePrice! : figures.realistic.price)} />
            <Step label={t('Marge')} value={signedEuro(marginOf(car))} tone={marginOf(car) >= 0 ? 'text-mojito' : 'text-coral'} />
          </dl>
          <div className="flex gap-2">
            {url && <a href={url} target="_blank" rel="noreferrer" className="btn btn-soft backdrop-blur-md">{t('Annonce')}<ArrowUpRight className="size-4" aria-hidden /></a>}
            <button type="button" className="btn btn-main" onClick={onOpen}>{t('Ouvrir la fiche')}</button>
          </div>
        </div>
      </div>
    </article>
  );
}

function Step({ label, value, tone = '' }: { label: string; value: string; tone?: string }) {
  return (
    <div>
      <dt className="text-sm text-mist">{label}</dt>
      <dd className={`font-display text-lg font-semibold whitespace-nowrap md:text-2xl ${tone}`}>{value}</dd>
    </div>
  );
}

function Todo({ cars, onOpen }: { cars: Car[]; onOpen: (id: string) => void }) {
  const { go } = useSession();
  const all = tasks(cars);
  return (
    <section className="panel flex flex-col p-5 md:p-6">
      <h2 className="text-xl font-semibold">{t('À faire')}</h2>
      {all.length === 0 && <p className="mt-3 text-mist">{t('Rien en attente. Cherche ta prochaine voiture.')}</p>}
      <ul className="mt-3 divide-y divide-line">
        {all.slice(0, 5).map(({ car, car: { vehicle }, text, own }) => (
          <li key={vehicle.id}>
            <button type="button" onClick={() => onOpen(vehicle.id)} className="flex w-full items-center gap-4 rounded-lg py-3 text-left hover:bg-white/4">
              <CarPhoto url={vehicle.imageUrl} className="h-12 w-17 shrink-0 rounded-lg" />
              <span className="min-w-0 flex-1">
                <span className="line-clamp-2 leading-snug font-medium">{own ? text : t(text)}</span>
                <span className="block truncate text-sm text-muted">{vehicle.year} · {vehicleTitle(vehicle)}</span>
              </span>
              <span className="shrink-0 text-sm font-medium">{signedEuro(marginOf(car))}</span>
            </button>
          </li>
        ))}
      </ul>
      {all.length > 5 && <div className="mt-auto border-t border-line pt-2"><More label={t('Voir les {count} voitures', { count: all.length })} onClick={() => go('/stock')} /></div>}
    </section>
  );
}

const SHOWN_STEPS = STATUSES.filter((status) => status !== 'ABANDONED');

function Pipeline({ cars }: { cars: Car[] }) {
  const { go, setStockGroup } = useSession();
  const count = (status: CrmStatus) => cars.filter((car) => car.vehicle.crmStatus === status).length;
  return (
    <ol className="strip panel mt-4 auto-cols-[minmax(8.5rem,1fr)] divide-x divide-line" aria-label={t('Étapes de tes voitures')}>
      {SHOWN_STEPS.map((status) => {
        const own = count(status);
        return (
          <li key={status}>
            <button
              type="button" className="flex h-full w-full flex-col gap-1 px-4 py-4 text-left hover:bg-white/4"
              onClick={() => {
                setStockGroup(groupOf(status));
                go('/stock');
              }}
            >
              <span className={`font-display text-xl font-semibold ${own ? '' : 'text-muted'}`}>{own}</span>
              <span className={`text-sm ${own ? 'text-ivory' : 'text-muted'}`}>{t(STATUS_LABELS[status])}</span>
            </button>
          </li>
        );
      })}
    </ol>
  );
}

/** Same scale for every car, so the bars compare; the figures stay readable without them. */
function Margins({ cars, onOpen }: { cars: Car[]; onOpen: (id: string) => void }) {
  const { go, settings } = useSession();
  const top = cars.filter((car) => car.vehicle.crmStatus !== 'ABANDONED').sort(byMargin).slice(0, 6);
  const most = Math.max(1, ...top.map((car) => Math.abs(marginOf(car))));
  const open = cars.filter((car) => groupOf(car.vehicle.crmStatus) !== 'Archivé');
  const reached = open.filter((car) => Math.round(car.report.roiPercent) >= settings.targetMarginPercent).length;
  if (!top.length) return null;
  return (
    <Section title={t('Marge par voiture')} action={<More label={t('Comparer')} onClick={() => go('/stock')} />}>
      {open.length > 0 && (
        <p className="-mt-2 mb-3 text-mist">
          {t('{count} sur {total} atteignent ta marge visée de {percent} %.', { count: reached, total: open.length, percent: settings.targetMarginPercent })}{' '}
          <button type="button" className="underline hover:text-ivory" onClick={() => go('/compte/preferences')}>{t('Changer')}</button>
        </p>
      )}
      <ul className="space-y-1">
        {top.map((car) => {
          const margin = marginOf(car);
          return (
            <li key={car.vehicle.id}>
              <button type="button" onClick={() => onOpen(car.vehicle.id)} className="w-full rounded-lg py-2.5 text-left hover:bg-white/4 md:px-2">
                <span className="flex items-baseline justify-between gap-4">
                  <span className="truncate">{vehicleTitle(car.vehicle)} <span className="text-sm text-muted">{car.vehicle.year}</span></span>
                  <span className="shrink-0 font-semibold tabular-nums">{signedEuro(margin)} <span className="inline-block w-12 text-right text-sm font-normal text-muted">{Math.round(car.report.roiPercent)} %</span></span>
                </span>
                <span className="mt-2 block h-1.5 rounded-r bg-white/6" aria-hidden>
                  <span className={`block h-full rounded-r ${margin >= 0 ? 'bg-mojito' : 'bg-coral'}`} style={{ width: `${(Math.abs(margin) / most) * 100}%` }} />
                </span>
              </button>
            </li>
          );
        })}
      </ul>
    </Section>
  );
}

const FRESH_MS = 30 * 60_000;
interface Kept { at: number; q: string; answer: SearchAnswer }
const cacheKey = (uid: string) => `flipus.market.${uid}`;

function kept(uid: string, q: string): SearchAnswer | undefined {
  try {
    const saved = JSON.parse(sessionStorage.getItem(cacheKey(uid)) ?? 'null') as Kept | null;
    return saved && saved.q === q && Date.now() - saved.at < FRESH_MS ? saved.answer : undefined;
  } catch {
    return undefined;
  }
}

/** Adverts on sale now for the model this person looks at most. */
function Market({ cars }: { cars: Car[] }) {
  const { account, entitlement, settings, startSearch } = useSession();
  const free = entitlement.plan === 'FREE';
  const [filters] = useState<Filters>(() => {
    const newest = cars[0]?.vehicle;
    return recentSearches(account.uid)[0] ?? { ...NO_FILTERS, q: newest ? `${newest.brand} ${newest.model}` : 'Volkswagen Golf' };
  });
  const id = `${JSON.stringify(filters)}|${settings.defaultMarket}`;
  const [answer, setAnswer] = useState(() => kept(account.uid, id));
  const [problem, setProblem] = useState<string>();
  // A free account has a few searches a day: none is used without a click.
  const [asked, setAsked] = useState(!free);
  const [open, setOpen] = useState<Result>();

  useEffect(() => {
    if (!asked || answer) return;
    const stop = new AbortController();
    setProblem(undefined);
    services.search(filters, stop.signal, settings.defaultMarket).then((found) => {
      if (stop.signal.aborted) return;
      setAnswer(found);
      try {
        sessionStorage.setItem(cacheKey(account.uid), JSON.stringify({ at: Date.now(), q: id, answer: found } satisfies Kept));
      } catch {
        // Too large or closed storage: the adverts are simply asked again next time.
      }
    }, (error) => {
      if (stop.signal.aborted) return;
      setProblem(errorText(error));
      setAsked(false);
    });
    return () => stop.abort();
  }, [asked, answer, filters, id, account.uid, settings.defaultMarket]);

  const shown = useMemo(() => answer && bestFirst(toResults(answer.items, settings.defaultMarket, undefined, answer.peers)).slice(0, 8), [answer, settings.defaultMarket]);
  return (
    <Section
      className="mt-12" title={t('En vente maintenant : {search}', { search: filters.q })}
      action={shown && <More label={t('Tout voir')} onClick={() => startSearch(filters)} />}
    >
      {problem && <div className="mb-4"><Notice tone="error">{problem}</Notice></div>}
      {!asked && !answer && (
        <button type="button" className="btn btn-soft" onClick={() => setAsked(true)}><RefreshCw className="size-4" aria-hidden />{t('Voir les annonces')}</button>
      )}
      {asked && !answer && (
        <div className="strip auto-cols-[minmax(16rem,1fr)] gap-4" role="status" aria-label={t('Chargement')}>
          {[0, 1, 2, 3].map((i) => <div key={i} className="panel h-72 animate-pulse" />)}
        </div>
      )}
      {shown?.length === 0 && <p className="text-mist">{t('Aucune annonce avec photo et prix pour le moment.')}</p>}
      {!!shown?.length && (
        <ul className="strip -mx-4 auto-cols-[15.5rem] gap-4 px-4 sm:mx-0 sm:auto-cols-[17rem] sm:px-0">
          {shown.map((result) => (
            <li key={result.listing.id}>
              <button type="button" onClick={() => setOpen(result)} className="group w-full text-left">
                <CarPhoto url={result.listing.imageUrl} className="aspect-[4/3] w-full rounded-[0.875rem]" />
                <span className="mt-3 flex items-baseline justify-between gap-3">
                  <span className="font-display text-xl font-semibold">{euro(result.listing.price!)}</span>
                  {result.market && result.market.margin > 0 && <span className="text-sm font-semibold text-mojito">{t('{margin} de marge', { margin: signedEuro(result.market.margin) })}</span>}
                </span>
                <span className="mt-0.5 block truncate group-hover:underline">{result.listing.title}</span>
                <span className="block truncate text-sm text-muted">{[result.listing.year || undefined, result.listing.mileageKm ? km(result.listing.mileageKm) : undefined, result.listing.sourceLabel].filter(Boolean).join(' · ')}</span>
              </button>
            </li>
          ))}
        </ul>
      )}
      {open && <ListingDrawer result={open} onClose={() => setOpen(undefined)} />}
    </Section>
  );
}

/** What the server watches for this account, and the plate check. */
function Watch() {
  const { entitlement, go } = useSession();
  const free = entitlement.plan === 'FREE';
  const [alerts, setAlerts] = useState<Alert[]>();
  const [events, setEvents] = useState<AlertEvent[]>([]);
  const [failed, setFailed] = useState(false);
  useEffect(() => {
    if (free) return;
    let on = true;
    Promise.all([services.alerts(), services.alertEvents()]).then(
      ([rules, found]) => {
        if (!on) return;
        setAlerts(rules);
        // Two alerts can find the same advert.
        setEvents(found.filter((event, i) => found.findIndex((other) => other.listing_url === event.listing_url) === i));
      },
      () => on && setFailed(true),
    );
    return () => {
      on = false;
    };
  }, [free]);
  const running = alerts?.filter((alert) => alert.enabled) ?? [];
  return (
    <Section title={t('Surveillance')} action={!free && <More label={t('Gérer')} onClick={() => go('/alertes')} />}>
      <div className="panel divide-y divide-line">
        {free && <Door title={t('Sois prévenu avant les autres')} text={t('Avec Pro, tes alertes arrivent sur ton téléphone.')} onClick={() => go('/compte/forfait')} />}
        {failed && <p className="p-5 text-mist">{t('Tes alertes ne se chargent pas pour le moment.')}</p>}
        {alerts && !running.length && <Door icon={<Plus className="size-5" aria-hidden />} title={t('Créer une alerte')} text={t('Fais une recherche, puis touche « M’alerter ».')} onClick={() => go('/recherche')} />}
        {running.slice(0, 3).map((alert) => (
          <div key={alert.id} className="flex items-center justify-between gap-4 p-5">
            <p className="min-w-0 truncate font-medium">{alert.name}</p>
            <p className="shrink-0 text-sm text-mist">{t('Active')}</p>
          </div>
        ))}
        {events.slice(0, 3).map((event) => (
          <a key={event.id} href={safeUrl(event.listing_url)} target="_blank" rel="noreferrer" className="flex items-center gap-4 p-4 hover:bg-white/4">
            <CarPhoto url={event.image_url ?? undefined} className="h-14 w-20 shrink-0 rounded-lg" />
            <span className="min-w-0 flex-1">
              <span className="block truncate font-medium">{event.title}</span>
              <span className="text-sm text-muted">{formatDate(event.created_at)}</span>
            </span>
            {event.price != null && <span className="font-semibold">{euro(event.price)}</span>}
          </a>
        ))}
        <Door icon={<IdCard className="size-5" aria-hidden />} title={t('Vérifier une plaque néerlandaise')} text={t('Kilométrage, contrôle technique et rappels.')} onClick={() => go('/plaque')} />
      </div>
    </Section>
  );
}

function Door({ icon, title, text, onClick }: { icon?: ReactNode; title: string; text: string; onClick: () => void }) {
  return (
    <button type="button" onClick={onClick} className="flex w-full items-center gap-4 p-5 text-left hover:bg-white/4">
      {icon && <span className="text-mist">{icon}</span>}
      <span className="min-w-0 flex-1"><span className="block font-medium">{title}</span><span className="block text-sm text-mist">{text}</span></span>
      <ArrowRight className="size-4 shrink-0 text-muted" aria-hidden />
    </button>
  );
}

/** First visit: nothing to count yet, so one clear way in. */
function Start() {
  const { go } = useSession();
  return (
    <article className="relative isolate flex min-h-[26rem] flex-col justify-end overflow-hidden rounded-[0.875rem] border border-line md:min-h-[30rem]">
      <img src={studio} alt="" width={1376} height={768} className="absolute inset-0 -z-10 size-full object-cover" />
      <div className="shade-soft absolute inset-0 -z-10" />
      <div className="max-w-2xl p-5 md:p-8">
        <h2 className="text-3xl font-semibold md:text-4xl">{t('Trouve ta première voiture')}</h2>
        <p className="mt-3 text-lg text-mist">{t('Ajoute une annonce à ton stock : son coût, sa revente et sa marge s’affichent ici.')}</p>
        <button type="button" className="btn btn-main mt-6" onClick={() => go('/recherche')}>{t('Chercher une voiture')}</button>
      </div>
    </article>
  );
}
