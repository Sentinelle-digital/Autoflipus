import { services } from '@services';
import { ArrowDown, CarFront, LayoutGrid, Plus, Table2 } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { CarPhoto, Empty, Field, Notice, NumberField, PageTitle, Spinner, Drawer, useAction } from '../components/ui';
import { VehicleDrawer } from '../components/VehicleDrawer';
import { GROUPS, STOCK_ORDERS, groupOf, marginOf, matching, totals, type Car, type Group } from '../lib/cars';
import { FREE_STOCK, useSession } from '../lib/context';
import { euro, km, signedEuro } from '../lib/format';
import { t } from '../lib/i18n';
import { prepReserve, retailPrice, suggestDeal } from '../lib/profit';
import { STATUS_LABELS, vehicleTitle } from '../lib/vehicle';

export function StockPage() {
  const { cars, stockError, entitlement, go, stockGroup: group, setStockGroup: setGroup } = useSession();
  const [openId, setOpenId] = useState<string>();
  const [adding, setAdding] = useState(false);
  const [table, setTable] = useState(false);
  const [typed, setTyped] = useState('');
  const [order, setOrder] = useState(0);
  if (stockError) return <Notice tone="error">{t('Ton stock ne se charge pas. Recharge la page.')}</Notice>;
  if (!cars) return <div className="grid h-60 place-items-center text-mist" role="status" aria-label={t('Chargement')}><Spinner /></div>;

  const full = entitlement.plan === 'FREE' && cars.length >= FREE_STOCK;
  const open = cars.find((car) => car.vehicle.id === openId);
  const figures = totals(cars);
  const found = matching(cars, typed);
  const of = (name: Group) => found.filter((car) => groupOf(car.vehicle.crmStatus) === name);
  const shown = (group ? of(group) : found).sort(STOCK_ORDERS[order][1]);

  return (
    <>
      <PageTitle title={t('Ton stock')}>
        <button type="button" className="btn btn-main" onClick={() => (full ? go('/compte') : setAdding(true))}>
          <Plus className="size-5" aria-hidden />{full ? t('Stock plein : voir Pro') : t('Ajouter une voiture')}
        </button>
      </PageTitle>

      {cars.length === 0 ? (
        <Empty icon={<CarFront className="size-8" strokeWidth={1.4} />} title={t('Aucune voiture pour le moment')} text={t('Ajoute une annonce trouvée ou entre une voiture toi-même. Elle apparaît aussi sur ton téléphone.')}>
          <button type="button" className="btn btn-soft" onClick={() => go('/recherche')}>{t('Chercher une voiture')}</button>
        </Empty>
      ) : (
        <>
          <dl className="panel mb-6 grid grid-cols-3 divide-x divide-line">
            <Figure label={t('Marge possible')} value={signedEuro(figures.possible + figures.expected)} />
            <Figure label={t('Argent investi')} value={euro(figures.invested)} />
            <Figure label={t('Marge gagnée')} value={signedEuro(figures.earned)} accent={figures.earned > 0} />
          </dl>
          {cars.length > 3 && (
            <div className="mb-3 flex flex-wrap gap-2">
              <input
                type="search" className="field min-w-56 flex-1" maxLength={80} aria-label={t('Chercher dans ton stock')}
                placeholder={t('Chercher dans ton stock')} value={typed} onChange={(event) => setTyped(event.target.value)}
              />
              {!table && (
                <select className="chip min-h-12 bg-obsidian" aria-label={t('Trier')} value={order} onChange={(event) => setOrder(Number(event.target.value))}>
                  {STOCK_ORDERS.map(([label], i) => <option key={label} value={i}>{t(label)}</option>)}
                </select>
              )}
            </div>
          )}
          <div className="mb-5 flex flex-wrap items-center gap-2">
            <button type="button" className="chip" aria-pressed={!group} onClick={() => setGroup(undefined)}>{t('Tout')} ({found.length})</button>
            {(Object.keys(GROUPS) as Group[]).map((name) => (
              <button key={name} type="button" className="chip" aria-pressed={group === name} onClick={() => setGroup(name)}>{t(name)} ({of(name).length})</button>
            ))}
            <div className="flex gap-2 md:ml-auto">
              <button type="button" className="chip" aria-pressed={!table} onClick={() => setTable(false)}><LayoutGrid className="size-4" aria-hidden />{t('Photos')}</button>
              <button type="button" className="chip" aria-pressed={table} onClick={() => setTable(true)}><Table2 className="size-4" aria-hidden />{t('Tableau')}</button>
            </div>
          </div>
          {shown.length === 0 && <p className="py-10 text-mist">{typed.trim() ? t('Aucune voiture ne correspond.') : t('Rien ici pour le moment.')}</p>}
          {shown.length > 0 && (table ? <Compare cars={shown} onOpen={setOpenId} /> : (
            <ul className="grid gap-x-4 gap-y-8 sm:grid-cols-2 xl:grid-cols-3">
              {shown.map((car) => <li key={car.vehicle.id}><Card car={car} onOpen={() => setOpenId(car.vehicle.id)} /></li>)}
            </ul>
          ))}
        </>
      )}
      {open && <VehicleDrawer car={open} onClose={() => setOpenId(undefined)} />}
      {adding && <AddDrawer onClose={() => setAdding(false)} onAdded={setOpenId} />}
    </>
  );
}

function Figure({ label, value, accent }: { label: string; value: string; accent?: boolean }) {
  return (
    <div className="px-3 py-4 md:px-6 md:py-5">
      <dt className="text-xs text-mist md:text-sm">{label}</dt>
      <dd className={`mt-1 font-display text-lg font-semibold md:text-3xl ${accent ? 'text-mojito' : ''}`}>{value}</dd>
    </div>
  );
}

function Card({ car, onOpen }: { car: Car; onOpen: () => void }) {
  const { vehicle, report: figures } = car;
  const margin = marginOf(car);
  return (
    <button type="button" onClick={onOpen} className="group w-full text-left">
      <span className="relative block">
        <CarPhoto url={vehicle.imageUrl} className="aspect-[16/10] w-full rounded-[0.875rem]" />
        <span className="absolute bottom-3 left-3 rounded-md bg-obsidian/85 px-2.5 py-1 text-sm font-medium">{t(STATUS_LABELS[vehicle.crmStatus])}</span>
      </span>
      <span className="mt-3 flex items-start justify-between gap-4">
        <span className="min-w-0">
          <span className="line-clamp-2 text-lg leading-snug font-medium group-hover:underline">{vehicleTitle(vehicle)}</span>
          <span className="mt-1 block truncate text-sm text-mist">{vehicle.year} · {km(vehicle.mileageKm)} · {euro(figures.total)}</span>
        </span>
        <span className="shrink-0 text-right">
          <span className={`block font-display text-xl font-semibold ${margin >= 0 ? 'text-mojito' : 'text-coral'}`}>{signedEuro(margin)}</span>
          <span className="block text-sm text-muted">{figures.sold !== undefined ? t('marge gagnée') : t('marge attendue')}</span>
        </span>
      </span>
    </button>
  );
}

const COLUMNS: [string, (car: Car) => number, (value: number) => string][] = [
  ['Année', (car) => car.vehicle.year, String],
  ['Kilomètres', (car) => car.vehicle.mileageKm, km],
  ['Prix demandé', (car) => car.vehicle.askingPrice, euro],
  ['Coût total', (car) => car.report.total, euro],
  ['Revente', (car) => (car.report.sold !== undefined ? car.vehicle.salePrice! : car.report.realistic.price), euro],
  ['Marge', marginOf, signedEuro],
  ['Rendement', (car) => car.report.roiPercent, (value) => `${Math.round(value)} %`],
];

function Compare({ cars, onOpen }: { cars: Car[]; onOpen: (id: string) => void }) {
  const [{ column, up }, setSort] = useState({ column: 5, up: false });
  const value = COLUMNS[column][1];
  const sorted = [...cars].sort((a, b) => (up ? value(a) - value(b) : value(b) - value(a)));
  return (
    <div className="panel overflow-x-auto">
      <table className="w-full min-w-[58rem] text-right tabular-nums">
        <thead className="border-b border-line text-sm text-mist">
          <tr>
            <th scope="col" className="px-4 py-3 text-left font-medium">{t('Voiture')}</th>
            {COLUMNS.map(([label], i) => (
              <th key={label} scope="col" aria-sort={i === column ? (up ? 'ascending' : 'descending') : undefined} className="px-2 last:pr-4">
                <button type="button" className={`inline-flex min-h-11 items-center gap-1 font-medium hover:text-ivory ${i === column ? 'text-ivory' : ''}`} onClick={() => setSort({ column: i, up: i === column ? !up : false })}>
                  {i === column && <ArrowDown className={`size-3.5 ${up ? 'rotate-180' : ''}`} aria-hidden />}{t(label)}
                </button>
              </th>
            ))}
          </tr>
        </thead>
        <tbody className="divide-y divide-line">
          {sorted.map((car) => (
            <tr key={car.vehicle.id} className="hover:bg-white/4">
              <th scope="row" className="max-w-72 text-left font-medium">
                <button type="button" onClick={() => onOpen(car.vehicle.id)} className="flex w-full items-center gap-3 px-4 py-3 text-left hover:underline">
                  <CarPhoto url={car.vehicle.imageUrl} className="h-11 w-16 shrink-0 rounded-md" />
                  <span className="min-w-0"><span className="block truncate">{vehicleTitle(car.vehicle)}</span><span className="block text-sm font-normal text-muted">{t(STATUS_LABELS[car.vehicle.crmStatus])}</span></span>
                </button>
              </th>
              {COLUMNS.map(([label, read, show]) => (
                <td key={label} className={`px-2 whitespace-nowrap last:pr-4 ${label === 'Marge' ? `font-semibold ${read(car) >= 0 ? 'text-mojito' : 'text-coral'}` : ''}`}>{show(read(car))}</td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

function AddDrawer({ onClose, onAdded }: { onClose: () => void; onAdded: (id: string) => void }) {
  const { settings } = useSession();
  const { busy, error, run } = useAction();
  const [brand, setBrand] = useState('');
  const [model, setModel] = useState('');
  const [year, setYear] = useState<number>();
  const [mileageKm, setMileage] = useState<number>();
  const [askingPrice, setPrice] = useState<number>();
  const ready = brand.trim() && model.trim() && year && year >= 1950 && year <= 2035 && askingPrice;

  const add = async (event: FormEvent) => {
    event.preventDefault();
    if (!ready) return;
    const deal = suggestDeal(askingPrice, settings.targetMarginPercent, settings.defaultMarket);
    let id = '';
    const done = await run(async () => {
      id = await services.addVehicle({
        brand, model, year, mileageKm: mileageKm ?? 0, askingPrice, fuel: 'À vérifier', originCountry: settings.defaultMarket,
        sellerType: 'UNKNOWN', negotiatedPrice: deal.offer, repairCost: prepReserve(askingPrice), resaleRealistic: deal.resale,
        resalePrudent: retailPrice(deal.resale * 0.94), resaleAmbitious: retailPrice(deal.resale * 1.06),
        crmStatus: 'TO_CONTACT', sourcePlatform: 'Manuel', missingFields: ['VIN (17 caractères)'],
      }, '');
    });
    if (!done) return;
    onClose();
    onAdded(id);
  };

  return (
    <Drawer title={t('Ajouter une voiture')} onClose={onClose}>
      <form onSubmit={add} className="space-y-4">
        <Field label={t('Marque')}>{(id) => <input id={id} className="field" required maxLength={80} autoFocus value={brand} onChange={(event) => setBrand(event.target.value)} />}</Field>
        <Field label={t('Modèle')}>{(id) => <input id={id} className="field" required maxLength={80} value={model} onChange={(event) => setModel(event.target.value)} />}</Field>
        <div className="grid grid-cols-2 gap-3">
          <NumberField live plain label={t('Année')} value={year} onSave={setYear} />
          <NumberField live label={t('Kilomètres')} value={mileageKm} onSave={setMileage} />
        </div>
        <NumberField live label={t('Prix demandé')} unit="€" value={askingPrice} onSave={setPrice} />
        {error && <Notice tone="error">{error}</Notice>}
        <button type="submit" className="btn btn-main w-full" disabled={busy || !ready}>{busy ? <Spinner /> : t('Ajouter')}</button>
      </form>
    </Drawer>
  );
}
