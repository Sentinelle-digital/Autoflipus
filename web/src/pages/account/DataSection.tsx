import { services } from '@services';
import { Download } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Drawer, Field, Notice, Spinner, useAction } from '../../components/ui';
import { useSession } from '../../lib/context';
import { saveFile, stockCsv } from '../../lib/files';
import { t } from '../../lib/i18n';
import { forgetSearches, recentSearches } from '../../lib/recent';
import { Group, Row } from '../../components/rows';

const LINKS = [
  ['Confidentialité', 'https://flipus.be/confidentialite'], ['Conditions', 'https://flipus.be/conditions'],
  ['Appli Android', 'https://flipus.be/telecharger'], ['Contact', 'https://flipus.be/contact'],
];

export function DataSection() {
  const { account, cars } = useSession();
  const [deleting, setDeleting] = useState(false);
  const [searches, setSearches] = useState(() => recentSearches(account.uid).length);
  const { busy, error, run } = useAction();
  const day = new Date().toISOString().slice(0, 10);
  return (
    <>
      <Group title={t('Télécharger')}>
        <Row title={t('Ton stock')} text={t('Un tableau pour Excel : prix, frais, marges et liens des annonces.')}>
          <button type="button" className="btn btn-soft" disabled={!cars?.length} onClick={() => saveFile(`flipus-stock-${day}.csv`, stockCsv(cars!), 'text/csv;charset=utf-8')}><Download className="size-4" aria-hidden />CSV</button>
        </Row>
        <Row title={t('Toutes tes données')} text={t('Profil, voitures, frais, notes, contrôles et alertes, dans un seul fichier.')}>
          <button
            type="button" className="btn btn-soft" disabled={busy}
            onClick={() => run(async () => saveFile(`flipus-${day}.json`, JSON.stringify(await services.exportData(), null, 2), 'application/json'))}
          >
            {busy ? <Spinner /> : <Download className="size-4" aria-hidden />}JSON
          </button>
        </Row>
        {error && <div className="p-5"><Notice tone="error">{error}</Notice></div>}
      </Group>

      <Group title={t('Effacer')}>
        <Row title={t('Dernières recherches')} text={searches ? t('Gardées dans ce navigateur seulement.') : t('Aucune recherche gardée dans ce navigateur.')}>
          <button
            type="button" className="btn btn-soft" disabled={!searches}
            onClick={() => {
              forgetSearches(account.uid);
              setSearches(0);
            }}
          >
            {t('Effacer')}
          </button>
        </Row>
        <Row title={t('Supprimer mon compte')} text={t('Efface tout, ici et sur ton téléphone. C’est définitif.')}>
          <button type="button" className="btn border border-coral/35 text-coral hover:bg-coral/10" onClick={() => setDeleting(true)}>{t('Supprimer')}</button>
        </Row>
      </Group>

      <p className="flex flex-wrap gap-x-6 text-mist">
        {LINKS.map(([label, url]) => <a key={url} className="py-2 underline hover:text-ivory" href={url} target="_blank" rel="noreferrer">{t(label)}</a>)}
      </p>
      {deleting && <DeleteAccount onClose={() => setDeleting(false)} />}
    </>
  );
}

function DeleteAccount({ onClose }: { onClose: () => void }) {
  const { account } = useSession();
  const needsPassword = account.password;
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
