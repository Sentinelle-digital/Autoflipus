import { services } from '@services';
import { CarFront, ExternalLink, Plus, Trash2 } from 'lucide-react';
import { useMemo, useState, type FormEvent } from 'react';
import { Block, Line } from '../components/ListingDrawer';
import { CarPhoto, Drawer, Empty, Field, Notice, NumberField, PageTitle, Spinner, useAction } from '../components/ui';
import { FREE_STOCK, useSession } from '../lib/context';
import { euro, km, parseAmount, safeUrl, signedEuro } from '../lib/format';
import { t } from '../lib/i18n';
import { prepReserve, report, retailPrice, suggestDeal, type Report } from '../lib/profit';
import {
  COST_FIELDS, STATUSES, STATUS_LABELS, vehicleTitle, type CrmStatus, type Expense, type NewVehicle, type Vehicle,
} from '../lib/vehicle';

const GROUPS: [string, CrmStatus[]][] = [
  ['À acheter', ['TO_CONTACT', 'VISIT_PLANNED', 'NEGOTIATING']],
  ['En stock', ['PURCHASED', 'IN_PREP', 'FOR_SALE']],
  ['Archivé', ['SOLD', 'ABANDONED']],
];

export function StockPage() {
  const { vehicles, stockError, expenses, entitlement, go } = useSession();
  const [openId, setOpenId] = useState<string>();
  const [adding, setAdding] = useState(false);
  const [group, setGroup] = useState<string>();
  const cars = useMemo(
    () => vehicles?.map((vehicle) => {
      const own = expenses.filter((expense) => expense.vehicleId === vehicle.id);
      return { vehicle, own, report: report(vehicle, own) };
    }),
    [vehicles, expenses],
  );
  if (stockError) return <Notice tone="error">{t('Ton stock ne se charge pas. Recharge la page.')}</Notice>;
  if (!cars) return <div className="grid h-60 place-items-center text-mojito" role="status" aria-label={t('Chargement')}><Spinner /></div>;

  const full = entitlement.plan === 'FREE' && cars.length >= FREE_STOCK;
  const open = cars.find((car) => car.vehicle.id === openId);
  const inStock = cars.filter((car) => GROUPS[1][1].includes(car.vehicle.crmStatus));
  const sum = (values: number[]) => values.reduce((total, value) => total + value, 0);
  const groups = GROUPS.map(([name, statuses]) => ({ name, cars: cars.filter((car) => statuses.includes(car.vehicle.crmStatus)) }));

  return (
    <>
      <PageTitle title={t('Ton stock')}>
        <button type="button" className="btn btn-main" onClick={() => (full ? go('/compte') : setAdding(true))}>
          <Plus className="size-5" aria-hidden />{full ? t('Stock plein : voir Pro') : t('Ajouter une voiture')}
        </button>
      </PageTitle>

      {cars.length === 0 ? (
        <Empty icon={<CarFront className="size-6" />} title={t('Aucune voiture pour le moment')} text={t('Ajoute une annonce trouvée ou entre une voiture toi-même. Elle apparaît aussi sur ton téléphone.')}>
          <button type="button" className="btn btn-soft" onClick={() => go('/')}>{t('Chercher une voiture')}</button>
        </Empty>
      ) : (
        <>
          <dl className="panel mb-6 grid grid-cols-3 divide-x divide-line">
            <Figure label={t('Argent investi')} value={euro(sum(inStock.map((car) => car.report.total)))} />
            <Figure label={t('Marge attendue')} value={signedEuro(sum(inStock.map((car) => car.report.realistic.margin)))} />
            <Figure label={t('Marge gagnée')} value={signedEuro(sum(cars.map((car) => car.report.sold ?? 0)))} accent />
          </dl>
          <div className="mb-5 flex flex-wrap gap-2">
            <button type="button" className="chip" aria-pressed={!group} onClick={() => setGroup(undefined)}>{t('Tout')} ({cars.length})</button>
            {groups.map(({ name, cars: own }) => (
              <button key={name} type="button" className="chip" aria-pressed={group === name} onClick={() => setGroup(name)}>{t(name)} ({own.length})</button>
            ))}
          </div>
          {groups.filter(({ name, cars: own }) => (group ? group === name : own.length)).map(({ name, cars: own }) => (
            <section key={name} className="mb-8">
              {!group && <h2 className="mb-3 text-lg font-bold text-mist">{t(name)}</h2>}
              {own.length === 0 && <p className="text-mist">{t('Rien ici pour le moment.')}</p>}
              <ul className="space-y-3">
                {own.map((car) => <li key={car.vehicle.id}><Row {...car} onOpen={() => setOpenId(car.vehicle.id)} /></li>)}
              </ul>
            </section>
          ))}
        </>
      )}
      {open && <VehicleDrawer {...open} onClose={() => setOpenId(undefined)} />}
      {adding && <AddDrawer onClose={() => setAdding(false)} onAdded={setOpenId} />}
    </>
  );
}

function Figure({ label, value, accent }: { label: string; value: string; accent?: boolean }) {
  return (
    <div className="px-3 py-4 md:px-6 md:py-5">
      <dt className="text-xs text-mist md:text-sm">{label}</dt>
      <dd className={`mt-1 font-display text-lg font-extrabold tabular-nums md:text-3xl ${accent ? 'text-mojito' : ''}`}>{value}</dd>
    </div>
  );
}

function Row({ vehicle, report: figures, onOpen }: { vehicle: Vehicle; report: Report; onOpen: () => void }) {
  const margin = figures.sold ?? figures.realistic.margin;
  return (
    <button type="button" onClick={onOpen} className="panel flex w-full items-center gap-4 p-3 text-left transition-colors hover:border-white/25">
      <CarPhoto url={vehicle.imageUrl} className="h-16 w-22 shrink-0 rounded-xl md:h-20 md:w-32" />
      <span className="min-w-0 flex-1">
        <span className="line-clamp-2 font-semibold md:text-lg">{vehicleTitle(vehicle)}</span>
        <span className="block truncate text-sm text-mist">{vehicle.year} · {km(vehicle.mileageKm)}</span>
        <span className="mt-1 inline-block rounded-full bg-white/8 px-2.5 py-0.5 text-xs font-semibold text-mist">{t(STATUS_LABELS[vehicle.crmStatus])}</span>
      </span>
      <span className="shrink-0 text-right">
        <span className={`block font-display text-lg font-extrabold tabular-nums md:text-xl ${margin >= 0 ? 'text-mojito' : 'text-coral'}`}>{signedEuro(margin)}</span>
        <span className="block text-xs text-muted">{figures.sold !== undefined ? t('marge gagnée') : t('marge attendue')}</span>
      </span>
    </button>
  );
}

function VehicleDrawer({ vehicle, own, report: figures, onClose }: { vehicle: Vehicle; own: Expense[]; report: Report; onClose: () => void }) {
  const { error, run } = useAction();
  const [confirming, setConfirming] = useState(false);
  const save = (fields: Partial<NewVehicle>) => void run(() => services.updateVehicle(vehicle.id, fields));
  const url = safeUrl(vehicle.listingUrl);
  const margin = figures.sold ?? figures.realistic.margin;
  return (
    <Drawer title={vehicleTitle(vehicle)} onClose={onClose}>
      <div className="flex items-end justify-between gap-4">
        <div>
          <p className="text-mist">{figures.sold !== undefined ? t('Marge gagnée') : t('Marge attendue')}</p>
          <p className={`font-display text-4xl font-extrabold tabular-nums ${margin >= 0 ? 'text-mojito' : 'text-coral'}`}>{signedEuro(margin)}</p>
        </div>
        <p className="text-right text-mist">{t('soit {percent} %', { percent: Math.round(figures.roiPercent) })}</p>
      </div>
      {error && <div className="mt-4"><Notice tone="error">{error}</Notice></div>}

      <div className="mt-5">
        <Field label={t('Étape')}>
          {(id) => (
            <select id={id} className="field" value={vehicle.crmStatus} onChange={(event) => save({ crmStatus: event.target.value as CrmStatus })}>
              {STATUSES.map((status) => <option key={status} value={status}>{t(STATUS_LABELS[status])}</option>)}
            </select>
          )}
        </Field>
      </div>

      <Block title={t('Achat et revente')}>
        <div className="grid grid-cols-2 gap-3">
          <NumberField label={t('Prix demandé')} unit="€" value={vehicle.askingPrice} onSave={(value) => save({ askingPrice: value ?? 0 })} />
          <NumberField label={t('Prix d’achat')} unit="€" value={vehicle.finalPurchasePrice} onSave={(finalPurchasePrice) => save({ finalPurchasePrice })} />
          <NumberField label={t('Prix de revente visé')} unit="€" value={vehicle.resaleRealistic} onSave={(value) => save({ resaleRealistic: value ?? 0, resalePrudent: retailPrice((value ?? 0) * 0.94), resaleAmbitious: retailPrice((value ?? 0) * 1.06) })} />
          <NumberField label={t('Vendue à')} unit="€" value={vehicle.salePrice} onSave={(salePrice) => save({ salePrice, ...(salePrice ? { crmStatus: 'SOLD' as const } : {}) })} />
        </div>
        <div className="mt-4 border-t border-line pt-3">
          <Line label={vehicle.finalPurchasePrice ? t('Achat') : t('Achat, prix négocié')} value={euro(figures.purchase)} />
          <Line label={t('Frais')} value={euro(figures.costs)} />
          <Line label={t('Coût total')} value={euro(figures.total)} strong />
        </div>
      </Block>

      <Block title={t('Frais')}>
        <Expenses vehicleId={vehicle.id} own={own} />
        <details className="mt-4 border-t border-line pt-3">
          <summary className="cursor-pointer py-1 font-semibold text-mist">{t('Frais prévus')}</summary>
          <div className="mt-3 grid grid-cols-2 gap-3">
            {COST_FIELDS.map(([field, label]) => (
              <NumberField key={field} label={t(label)} unit="€" value={vehicle[field]} onSave={(value) => save({ [field]: value ?? 0 })} />
            ))}
            <NumberField label={t('Frais de vente')} unit="€" value={vehicle.sellingFees} onSave={(value) => save({ sellingFees: value ?? 0 })} />
          </div>
        </details>
      </Block>

      <Block title={t('La voiture')}>
        <div className="grid grid-cols-2 gap-3">
          <NumberField plain label={t('Année')} value={vehicle.year} onSave={(value) => save({ year: value ?? vehicle.year })} />
          <NumberField label={t('Kilomètres')} value={vehicle.mileageKm} onSave={(value) => save({ mileageKm: value ?? 0 })} />
        </div>
        <div className="mt-3 space-y-3">
          <TextField label={t('Numéro de châssis (VIN)')} value={vehicle.vin} maxLength={40} onSave={(vin) => save({ vin })} />
          <TextField label={t('Téléphone du vendeur')} type="tel" value={vehicle.sellerPhone} maxLength={40} onSave={(sellerPhone) => save({ sellerPhone })} />
          <TextField label={t('À ne pas oublier')} value={vehicle.reminderText} maxLength={300} onSave={(reminderText) => save({ reminderText })} />
        </div>
        {url && <a className="btn btn-soft mt-4 w-full" href={url} target="_blank" rel="noreferrer">{t('Voir l’annonce')}<ExternalLink className="size-4" aria-hidden /></a>}
      </Block>

      {confirming ? (
        <div className="mt-5 rounded-2xl border border-coral/35 p-4">
          <p className="font-semibold">{t('Supprimer cette voiture, ici et sur ton téléphone ?')}</p>
          <div className="mt-3 flex gap-3">
            <button type="button" className="btn btn-soft" onClick={() => setConfirming(false)}>{t('Annuler')}</button>
            <button type="button" className="btn bg-coral text-obsidian" onClick={async () => (await run(() => services.deleteVehicle(vehicle.id))) && onClose()}>{t('Supprimer')}</button>
          </div>
        </div>
      ) : (
        <button type="button" className="btn mt-5 text-coral hover:bg-coral/10" onClick={() => setConfirming(true)}><Trash2 className="size-4" aria-hidden />{t('Supprimer la voiture')}</button>
      )}
    </Drawer>
  );
}

function TextField({ label, value = '', type = 'text', maxLength, onSave }: { label: string; value?: string; type?: string; maxLength: number; onSave: (value: string) => void }) {
  return (
    <Field label={label}>
      {(id) => (
        <input
          key={value} id={id} type={type} className="field" defaultValue={value} maxLength={maxLength} autoComplete="off"
          onBlur={(event) => event.target.value.trim() !== value && onSave(event.target.value)}
        />
      )}
    </Field>
  );
}

function Expenses({ vehicleId, own }: { vehicleId: string; own: Expense[] }) {
  const [label, setLabel] = useState('');
  const [amount, setAmount] = useState('');
  const { busy, error, run } = useAction();
  const value = parseAmount(amount);
  const add = async (event: FormEvent) => {
    event.preventDefault();
    if (value && (await run(() => services.addExpense(vehicleId, label, value)))) {
      setLabel('');
      setAmount('');
    }
  };
  return (
    <>
      <ul>
        {own.map((expense) => (
          <li key={expense.id} className="flex items-center gap-3 border-b border-line py-1.5">
            <span className="min-w-0 flex-1 truncate">{expense.label}</span>
            <span className="font-semibold tabular-nums">{euro(expense.amount)}</span>
            <button type="button" className="grid size-10 place-items-center rounded-full text-muted hover:bg-white/8 hover:text-coral" aria-label={t('Supprimer {name}', { name: expense.label })} onClick={() => run(() => services.deleteExpense(expense.id))}>
              <Trash2 className="size-4" aria-hidden />
            </button>
          </li>
        ))}
      </ul>
      <form onSubmit={add} className="mt-3 flex gap-2">
        <input className="field min-w-0 flex-1" aria-label={t('Nom du frais')} placeholder={t('Pneus, plaque…')} maxLength={160} required value={label} onChange={(event) => setLabel(event.target.value)} />
        <input className="field w-24! shrink-0" aria-label={t('Montant')} placeholder="€" inputMode="numeric" required value={amount} onChange={(event) => setAmount(event.target.value)} />
        <button type="submit" className="btn btn-soft w-12 shrink-0 p-0!" disabled={busy || !value || !label.trim()} aria-label={t('Ajouter le frais')}><Plus className="size-5" aria-hidden /></button>
      </form>
      {error && <div className="mt-3"><Notice tone="error">{error}</Notice></div>}
    </>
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
