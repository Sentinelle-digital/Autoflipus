import { services } from '@services';
import { ExternalLink, Plus, Trash2 } from 'lucide-react';
import { useEffect, useState, type FormEvent } from 'react';
import type { Car } from '../lib/cars';
import { euro, formatDate, km, parseAmount, safeUrl, signedEuro } from '../lib/format';
import { t } from '../lib/i18n';
import { retailPrice } from '../lib/profit';
import { CHECKLIST, COST_FIELDS, STATUSES, STATUS_LABELS, vehicleTitle, type CrmStatus, type Expense, type NewVehicle } from '../lib/vehicle';
import type { Note, VehicleCheck } from '../services/types';
import { Block, Line } from './ListingDrawer';
import { CarPhoto, Drawer, Field, Notice, NumberField, useAction } from './ui';

export function VehicleDrawer({ car: { vehicle, own, report: figures }, onClose }: { car: Car; onClose: () => void }) {
  const { error, run } = useAction();
  const [confirming, setConfirming] = useState(false);
  const save = (fields: Partial<NewVehicle>) => void run(() => services.updateVehicle(vehicle.id, fields));
  const url = safeUrl(vehicle.listingUrl);
  const margin = figures.sold ?? figures.realistic.margin;
  return (
    <Drawer title={vehicleTitle(vehicle)} onClose={onClose}>
      <CarPhoto large url={vehicle.imageUrl} className="mb-3 aspect-[16/10] w-full rounded-[0.875rem]" />
      <p className="mb-5 text-mist">
        {[vehicle.year, km(vehicle.mileageKm), t(vehicle.fuel), vehicle.gearbox && t(vehicle.gearbox), vehicle.location].filter(Boolean).join(' · ')}
      </p>
      <div className="flex items-end justify-between gap-4">
        <div>
          <p className="text-mist">{figures.sold !== undefined ? t('Marge gagnée') : t('Marge attendue')}</p>
          <p className={`font-display text-4xl font-semibold tabular-nums ${margin >= 0 ? 'text-mojito' : 'text-coral'}`}>{signedEuro(margin)}</p>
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
        {figures.sold === undefined && (
          <dl className="mt-4 grid grid-cols-3 divide-x divide-line border-t border-line pt-4">
            {([['Prudent', figures.prudent], ['Réaliste', figures.realistic], ['Ambitieux', figures.ambitious]] as const).map(([name, { price, margin: left }]) => (
              <div key={name} className="px-3 first:pl-0">
                <dt className="text-sm text-muted">{t(name)}</dt>
                <dd className="font-semibold tabular-nums">{euro(price)}</dd>
                <dd className={`text-sm tabular-nums ${left >= 0 ? 'text-mojito' : 'text-coral'}`}>{signedEuro(left)}</dd>
              </div>
            ))}
          </dl>
        )}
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

      <Block title={t('Contrôles avant achat')}><Checks vehicleId={vehicle.id} /></Block>
      <Block title={t('Notes')}><Notes vehicleId={vehicle.id} /></Block>

      {confirming ? (
        <div className="mt-5 rounded-[0.875rem] border border-coral/35 p-4">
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

const NOT_LOADED = 'Cette partie ne se charge pas. Recharge la page.';

function Checks({ vehicleId }: { vehicleId: string }) {
  const [checks, setChecks] = useState<VehicleCheck[]>();
  const [failed, setFailed] = useState(false);
  const { error, run } = useAction();
  useEffect(() => services.watchChecks(vehicleId, setChecks, () => setFailed(true)), [vehicleId]);
  if (failed) return <Notice tone="error">{t(NOT_LOADED)}</Notice>;
  const done = new Set(checks?.filter((check) => check.completed).map((check) => check.checkKey));
  return (
    <>
      <p className="mb-2 text-mist">{t('{count} sur {total} faits', { count: CHECKLIST.filter(([key]) => done.has(key)).length, total: CHECKLIST.length })}</p>
      <ul className="divide-y divide-line">
        {CHECKLIST.map(([key, label]) => (
          <li key={key}>
            <label className="flex min-h-11 cursor-pointer items-center gap-3 py-2">
              <input
                type="checkbox" className="size-5 shrink-0 accent-mojito" disabled={!checks} checked={done.has(key)}
                onChange={(event) => void run(() => services.setCheck(vehicleId, key, label, event.target.checked))}
              />
              <span className={done.has(key) ? 'text-mist' : ''}>{t(label)}</span>
            </label>
          </li>
        ))}
      </ul>
      {error && <div className="mt-3"><Notice tone="error">{error}</Notice></div>}
    </>
  );
}

function Notes({ vehicleId }: { vehicleId: string }) {
  const [notes, setNotes] = useState<Note[]>([]);
  const [failed, setFailed] = useState(false);
  const [text, setText] = useState('');
  const { busy, error, run } = useAction();
  useEffect(() => services.watchNotes(vehicleId, setNotes, () => setFailed(true)), [vehicleId]);
  if (failed) return <Notice tone="error">{t(NOT_LOADED)}</Notice>;
  const add = async (event: FormEvent) => {
    event.preventDefault();
    if (text.trim() && (await run(() => services.addNote(vehicleId, text)))) setText('');
  };
  return (
    <>
      <form onSubmit={add}>
        <textarea className="field min-h-24 py-3" aria-label={t('Nouvelle note')} placeholder={t('Ce que le vendeur a dit, un défaut vu sur place…')} maxLength={4000} value={text} onChange={(event) => setText(event.target.value)} />
        <button type="submit" className="btn btn-soft mt-2" disabled={busy || !text.trim()}>{t('Ajouter la note')}</button>
      </form>
      {error && <div className="mt-3"><Notice tone="error">{error}</Notice></div>}
      <ul className="mt-3 divide-y divide-line">
        {notes.map((note) => (
          <li key={note.id} className="flex items-start gap-3 py-3">
            <div className="min-w-0 flex-1">
              <p className="break-words whitespace-pre-wrap">{note.content}</p>
              <p className="mt-1 text-sm text-muted">{formatDate(note.createdAtMs)}</p>
            </div>
            <button type="button" className="grid size-10 shrink-0 place-items-center rounded-[0.625rem] text-muted hover:bg-white/8 hover:text-coral" aria-label={t('Supprimer la note')} disabled={busy} onClick={() => run(() => services.deleteNote(note.id))}>
              <Trash2 className="size-4" aria-hidden />
            </button>
          </li>
        ))}
      </ul>
    </>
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

