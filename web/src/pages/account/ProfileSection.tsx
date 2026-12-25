import { services } from '@services';
import { useState, type FormEvent } from 'react';
import { Field, Notice, Spinner, useAction } from '../../components/ui';
import { totals } from '../../lib/cars';
import { useSession } from '../../lib/context';
import { formatDate, signedEuro } from '../../lib/format';
import { t } from '../../lib/i18n';
import { Group, Row } from '../../components/rows';

export function ProfileSection() {
  const { account, settings, cars, go } = useSession();
  const [name, setName] = useState<string>();
  const [saved, setSaved] = useState(false);
  const { busy, error, run } = useAction();
  const shown = name ?? settings.displayName;
  const changed = shown.trim() !== settings.displayName && !!shown.trim();
  const save = async (event: FormEvent) => {
    event.preventDefault();
    if (!changed) return;
    if (await run(() => services.saveSettings({ ...settings, displayName: shown.trim().slice(0, 120) }))) {
      setName(undefined);
      setSaved(true);
    }
  };
  const figures = cars && totals(cars);
  return (
    <>
      <Group title={t('Profil')}>
        <form onSubmit={save} className="p-5">
          <Field label={t('Nom affiché')}>
            {(id) => (
              <div className="flex gap-2">
                <input
                  id={id} className="field min-w-0 flex-1" maxLength={120} autoComplete="name" value={shown}
                  onChange={(event) => {
                    setName(event.target.value);
                    setSaved(false);
                  }}
                />
                <button type="submit" className="btn btn-main" disabled={busy || !changed}>{busy ? <Spinner /> : t('Enregistrer')}</button>
              </div>
            )}
          </Field>
          <p className="mt-2 text-sm text-mist" role="status">{saved ? t('Enregistré, ici et sur ton téléphone.') : t('Le même nom apparaît dans l’appli Android.')}</p>
          {error && <div className="mt-3"><Notice tone="error">{error}</Notice></div>}
        </form>
        <Row title={t('Adresse e-mail')} text={account.email}>
          <span className={`text-sm ${account.emailVerified ? 'text-mist' : 'text-amber'}`}>{account.emailVerified ? t('Confirmée') : t('À confirmer')}</span>
        </Row>
        {account.createdAt && <Row title={t('Compte créé le')}><span className="text-mist">{formatDate(account.createdAt)}</span></Row>}
      </Group>

      {figures && (
        <section>
          <div className="flex items-baseline justify-between gap-4">
            <h2 className="text-xl font-semibold">{t('Ton activité')}</h2>
            <button type="button" className="py-2 text-mist hover:text-ivory" onClick={() => go('/stock')}>{t('Voir le stock')}</button>
          </div>
          <dl className="panel mt-4 grid grid-cols-2 md:grid-cols-4 md:divide-x md:divide-line">
            {([
              ['À acheter', figures.wanted], ['En stock', figures.owned], ['Vendues', figures.sold], ['Marge gagnée', signedEuro(figures.earned)],
            ] as const).map(([label, value]) => (
              <div key={label} className="p-5">
                <dt className="text-sm text-mist">{t(label)}</dt>
                <dd className="mt-1 font-display text-2xl font-semibold whitespace-nowrap">{value}</dd>
              </div>
            ))}
          </dl>
        </section>
      )}
    </>
  );
}
