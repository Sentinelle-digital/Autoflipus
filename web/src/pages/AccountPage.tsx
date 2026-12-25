import { services } from '@services';
import { Check, LogOut } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { LanguageSwitch } from '../components/LanguageSwitch';
import { Drawer, Field, Notice, NumberField, PageTitle, Spinner, useAction } from '../components/ui';
import { useSession } from '../lib/context';
import { formatDate } from '../lib/format';
import { t } from '../lib/i18n';
import type { Entitlement } from '../services/types';

const OFFERS = [
  { plan: 'FREE', name: 'Gratuit', price: '0 €', perks: ['5 recherches par jour, 10 résultats visibles', '5 voitures en stock', 'Contrôle de plaque néerlandaise'] },
  { plan: 'PRO', name: 'Pro', price: '19,99 €', perks: ['Recherches et résultats illimités', 'Alertes sur ton téléphone', 'Stock illimité'] },
  { plan: 'BUSINESS', name: 'Business', price: '49,99 €', perks: ['Tout le forfait Pro', 'Jusqu’à 3 comptes'] },
] as const;

function planText({ plan, trialEndsAt, trialOpenEnded }: Entitlement): string {
  if (plan === 'FREE') return t('Tu es en forfait Gratuit.');
  if (!trialEndsAt) return t('Ton forfait est actif, ici et sur ton téléphone.');
  // While Pro is not on sale, nobody loses it at the end date.
  return trialOpenEnded
    ? t('Pro est offert jusqu’à son ouverture à la vente. Rien ne sera prélevé.')
    : t('Pro est offert jusqu’au {date}. Rien ne sera prélevé.', { date: formatDate(trialEndsAt) });
}

export function AccountPage() {
  const { account, entitlement, settings } = useSession();
  const [deleting, setDeleting] = useState(false);
  const { error, run } = useAction();
  return (
    <>
      <PageTitle title={settings.displayName || account.name || t('Ton compte')}>
        <button type="button" className="btn btn-soft" onClick={() => run(services.signOut)}><LogOut className="size-4" aria-hidden />{t('Se déconnecter')}</button>
      </PageTitle>
      <p className="-mt-4 mb-6 text-mist">{account.email}</p>
      {error && <Notice tone="error">{error}</Notice>}

      <section>
        <h2 className="text-xl font-bold">{t('Forfait')}</h2>
        <p className="mt-1 text-mist">{planText(entitlement)}</p>
        <div className="mt-4 grid gap-4 lg:grid-cols-3">
          {OFFERS.map(({ plan, name, price, perks }) => {
            const current = plan === entitlement.plan;
            return (
              <article key={plan} className={`panel flex flex-col p-5 ${current ? 'border-mojito/60!' : ''}`}>
                <div className="flex items-center justify-between">
                  <h3 className="text-lg font-bold">{t(name)}</h3>
                  {(current || plan !== 'FREE') && (
                    <span className={`rounded-md px-2.5 py-1 text-sm font-semibold ${current ? 'bg-mojito text-obsidian' : 'bg-white/10 text-mist'}`}>{current ? t('Ton forfait') : t('Bientôt')}</span>
                  )}
                </div>
                <p className="mt-3 font-display text-3xl font-semibold">{price}<span className="font-sans text-base font-medium text-mist"> {t('/ mois')}</span></p>
                <ul className="mt-4 space-y-2 text-mist">
                  {perks.map((perk) => <li key={perk} className="flex gap-2"><Check className="mt-1 size-4 shrink-0 text-mojito" aria-hidden />{t(perk)}</li>)}
                </ul>
              </article>
            );
          })}
        </div>
      </section>

      <Preferences />

      <section className="mt-10 border-t border-line pt-6">
        <h2 className="text-xl font-bold">{t('Langue')}</h2>
        <div className="mt-3"><LanguageSwitch /></div>
      </section>

      <section className="mt-10 flex flex-wrap items-center gap-x-6 gap-y-2 border-t border-line pt-6 text-mist">
        <a className="py-2 underline hover:text-ivory" href="https://flipus.be/telecharger" target="_blank" rel="noreferrer">{t('Appli Android')}</a>
        <a className="py-2 underline hover:text-ivory" href="https://flipus.be/confidentialite" target="_blank" rel="noreferrer">{t('Confidentialité')}</a>
        <a className="py-2 underline hover:text-ivory" href="https://flipus.be/contact" target="_blank" rel="noreferrer">{t('Contact')}</a>
        <button type="button" className="ml-auto py-2 text-coral hover:underline" onClick={() => setDeleting(true)}>{t('Supprimer mon compte')}</button>
      </section>
      {deleting && <DeleteAccount onClose={() => setDeleting(false)} />}
    </>
  );
}

function Preferences() {
  const { settings } = useSession();
  const { error, run } = useAction();
  const save = (change: Partial<typeof settings>) => run(() => services.saveSettings({ ...settings, ...change }));
  return (
    <section className="mt-10 border-t border-line pt-6">
      <h2 className="text-xl font-bold">{t('Tes réglages')}</h2>
      <div className="mt-3 grid max-w-xl gap-4 sm:grid-cols-2">
        <Field label={t('Tu revends en')}>
          {(id) => (
            <select id={id} className="field" value={settings.defaultMarket} onChange={(event) => save({ defaultMarket: event.target.value })}>
              {[['BE', 'Belgique'], ['NL', 'Pays-Bas'], ['LU', 'Luxembourg'], ['FR', 'France'], ['DE', 'Allemagne'], ['ES', 'Espagne']].map(([code, label]) => <option key={code} value={code}>{t(label)}</option>)}
            </select>
          )}
        </Field>
        <NumberField label={t('Marge visée')} unit="%" value={settings.targetMarginPercent} onSave={(value) => save({ targetMarginPercent: Math.min(100, value ?? 15) })} />
      </div>
      {error && <div className="mt-3"><Notice tone="error">{error}</Notice></div>}
    </section>
  );
}

function DeleteAccount({ onClose }: { onClose: () => void }) {
  const needsPassword = services.usesPassword();
  const [password, setPassword] = useState('');
  const { busy, error, run } = useAction();
  const submit = (event: FormEvent) => {
    event.preventDefault();
    void run(async () => {
      await services.confirmIdentity(needsPassword ? password : undefined);
      await services.deleteAccount();
    });
  };
  return (
    <Drawer title={t('Supprimer mon compte')} onClose={onClose}>
      <form onSubmit={submit} className="space-y-4">
        <p>{t('Ton stock, tes alertes et ton compte seront effacés, ici et sur ton téléphone. C’est définitif.')}</p>
        {needsPassword ? (
          <Field label={t('Mot de passe')}>{(id) => <input id={id} type="password" required autoComplete="current-password" className="field" value={password} onChange={(event) => setPassword(event.target.value)} />}</Field>
        ) : (
          <p className="text-mist">{t('Google te demandera de confirmer ton compte.')}</p>
        )}
        {error && <Notice tone="error">{error}</Notice>}
        <button type="submit" className="btn w-full bg-coral text-obsidian" disabled={busy}>{busy ? <Spinner /> : t('Tout effacer')}</button>
      </form>
    </Drawer>
  );
}
