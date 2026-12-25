import { services } from '@services';
import { useState, type FormEvent } from 'react';
import { Drawer, Field, Notice, Spinner, useAction } from '../../components/ui';
import { useSession } from '../../lib/context';
import { formatDate } from '../../lib/format';
import { t } from '../../lib/i18n';
import { Group, Row } from '../../components/rows';

type Panel = 'password' | 'email' | 'devices';

export function SecuritySection() {
  const { account } = useSession();
  const [panel, setPanel] = useState<Panel>();
  const [done, setDone] = useState<string>();
  const { busy, error, run } = useAction();
  const open = (next: Panel) => {
    setDone(undefined);
    setPanel(next);
  };
  const finish = (text: string) => {
    setPanel(undefined);
    setDone(text);
  };
  return (
    <>
      {done && <Notice>{done}</Notice>}
      {error && <Notice tone="error">{error}</Notice>}
      <Group title={t('Connexion')}>
        <Row title="Google" text={account.google ? t('Relié à ton compte') : t('Pour te connecter sans mot de passe.')}>
          {!account.google && <button type="button" className="btn btn-soft" disabled={busy} onClick={() => run(services.linkGoogle)}>{busy ? <Spinner /> : t('Relier Google')}</button>}
        </Row>
        <Row title={t('Mot de passe')} text={account.password ? t('Actif') : t('Ajoute-en un pour entrer aussi avec ton adresse e-mail.')}>
          <button type="button" className="btn btn-soft" onClick={() => open('password')}>{account.password ? t('Changer') : t('Ajouter')}</button>
        </Row>
        {/* With Google linked, the address is the one of the Google account. */}
        {account.password && !account.google && (
          <Row title={t('Adresse e-mail')} text={account.email}>
            <button type="button" className="btn btn-soft" onClick={() => open('email')}>{t('Changer')}</button>
          </Row>
        )}
      </Group>
      <Group title={t('Appareils')}>
        {account.lastSignInAt && <Row title={t('Dernière connexion')}><span className="text-mist">{formatDate(account.lastSignInAt)}</span></Row>}
        <Row title={t('Déconnecter tous les appareils')} text={t('Utile si tu as perdu ton téléphone ou utilisé un autre ordinateur.')}>
          <button type="button" className="btn btn-soft" onClick={() => open('devices')}>{t('Tout déconnecter')}</button>
        </Row>
      </Group>
      {panel === 'password' && <PasswordDrawer onClose={() => setPanel(undefined)} onDone={() => finish(t('Ton mot de passe est enregistré.'))} />}
      {panel === 'email' && <EmailDrawer onClose={() => setPanel(undefined)} onDone={(email) => finish(t('Ouvre le lien envoyé à {email} pour valider le changement.', { email }))} />}
      {panel === 'devices' && <DevicesDrawer onClose={() => setPanel(undefined)} />}
    </>
  );
}

function PasswordInput({ label, value, fresh, onChange }: { label: string; value: string; fresh?: boolean; onChange: (value: string) => void }) {
  return (
    <Field label={label}>
      {(id) => <input id={id} type="password" required minLength={fresh ? 8 : undefined} autoComplete={fresh ? 'new-password' : 'current-password'} className="field" value={value} onChange={(event) => onChange(event.target.value)} />}
    </Field>
  );
}

function PasswordDrawer({ onClose, onDone }: { onClose: () => void; onDone: () => void }) {
  const { account } = useSession();
  // Kept from the start: the account changes while the form is still open.
  const [known] = useState(account.password);
  const [current, setCurrent] = useState('');
  const [next, setNext] = useState('');
  const { busy, error, run } = useAction();
  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const saved = await run(async () => {
      await services.confirmIdentity(known ? current : undefined);
      await services.setPassword(next);
    });
    if (saved) onDone();
  };
  return (
    <Drawer title={known ? t('Changer le mot de passe') : t('Ajouter un mot de passe')} onClose={onClose}>
      <form onSubmit={submit} className="space-y-4">
        {known
          ? <PasswordInput label={t('Mot de passe actuel')} value={current} onChange={setCurrent} />
          : <p className="text-mist">{t('Google te demandera de confirmer ton compte.')}</p>}
        <PasswordInput fresh label={t('Nouveau mot de passe, 8 caractères ou plus')} value={next} onChange={setNext} />
        {error && <Notice tone="error">{error}</Notice>}
        <button type="submit" className="btn btn-main w-full" disabled={busy}>{busy ? <Spinner /> : t('Enregistrer')}</button>
      </form>
    </Drawer>
  );
}

function EmailDrawer({ onClose, onDone }: { onClose: () => void; onDone: (email: string) => void }) {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const { busy, error, run } = useAction();
  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const sent = await run(async () => {
      await services.confirmIdentity(password);
      await services.changeEmail(email.trim());
    });
    if (sent) onDone(email.trim());
  };
  return (
    <Drawer title={t('Changer d’adresse e-mail')} onClose={onClose}>
      <form onSubmit={submit} className="space-y-4">
        <Field label={t('Nouvelle adresse e-mail')}>{(id) => <input id={id} type="email" required maxLength={160} autoComplete="email" className="field" value={email} onChange={(event) => setEmail(event.target.value)} />}</Field>
        <PasswordInput label={t('Mot de passe')} value={password} onChange={setPassword} />
        <p className="text-mist">{t('L’adresse change quand tu ouvres le lien reçu. Tu devras ensuite te reconnecter.')}</p>
        {error && <Notice tone="error">{error}</Notice>}
        <button type="submit" className="btn btn-main w-full" disabled={busy}>{busy ? <Spinner /> : t('Envoyer le lien')}</button>
      </form>
    </Drawer>
  );
}

function DevicesDrawer({ onClose }: { onClose: () => void }) {
  const { busy, error, run } = useAction();
  return (
    <Drawer title={t('Déconnecter tous les appareils')} onClose={onClose}>
      <div className="space-y-4">
        <p>{t('Tu devras te reconnecter partout, ici aussi. Un appareil déjà ouvert peut rester connecté jusqu’à une heure.')}</p>
        {error && <Notice tone="error">{error}</Notice>}
        <button type="button" className="btn btn-main w-full" disabled={busy} onClick={() => run(services.signOutEverywhere)}>{busy ? <Spinner /> : t('Tout déconnecter')}</button>
      </div>
    </Drawer>
  );
}
