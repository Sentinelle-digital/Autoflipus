import { services } from '@services';
import { CarFront, RefreshCw, Search } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { LanguageSwitch } from '../components/LanguageSwitch';
import { Field, Notice, Spinner, useAction } from '../components/ui';
import { t } from '../lib/i18n';

const POINTS = [
  { icon: Search, text: 'Une seule recherche en Belgique et aux Pays-Bas' },
  { icon: CarFront, text: 'Ta marge calculée, frais compris' },
  { icon: RefreshCw, text: 'Le même stock que sur ton téléphone' },
];

export function SignInPage() {
  const [mode, setMode] = useState<'in' | 'up'>('in');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [resetSent, setResetSent] = useState(false);
  const { busy, error, run } = useAction();

  const submit = (event: FormEvent) => {
    event.preventDefault();
    void run(() => (mode === 'in' ? services.signIn(email.trim(), password) : services.signUp(email.trim(), password)));
  };

  return (
    <div className="relative grid min-h-dvh overflow-hidden lg:grid-cols-[1.1fr_1fr]">
      <div className="pointer-events-none absolute -top-40 -left-40 size-[42rem] rounded-full bg-mojito/12 blur-[120px]" aria-hidden />
      <section className="relative flex flex-col justify-between gap-10 px-6 pt-8 sm:px-12 lg:py-12">
        <img src="/logo-flipus.webp" alt="Flipus" width={400} height={194} className="h-14 w-auto self-start lg:h-16" />
        <div className="max-w-xl">
          <h1 className="text-4xl leading-[1.05] font-extrabold sm:text-5xl lg:text-6xl">{t('Sache ce que tu gagnes avant d’acheter.')}</h1>
          <ul className="mt-8 hidden space-y-4 text-lg text-mist sm:block">
            {POINTS.map(({ icon: Icon, text }) => (
              <li key={text} className="flex items-center gap-4">
                <Icon className="size-5 shrink-0 text-mojito" aria-hidden />
                {t(text)}
              </li>
            ))}
          </ul>
        </div>
        <div className="hidden lg:block"><LanguageSwitch /></div>
      </section>

      <section className="relative grid place-items-center px-4 py-10 sm:px-12">
        <div className="panel rise w-full max-w-md p-6 sm:p-8">
          <h2 className="text-2xl font-bold">{mode === 'in' ? t('Connexion') : t('Créer un compte')}</h2>
          <p className="mt-1 text-mist">{t('Le même compte que dans l’appli Android.')}</p>
          <button type="button" className="btn mt-6 w-full bg-ivory text-obsidian hover:bg-white" disabled={busy} onClick={() => run(services.signInWithGoogle)}>
            <GoogleMark />
            {t('Continuer avec Google')}
          </button>
          <div className="my-5 flex items-center gap-4 text-sm text-muted before:h-px before:flex-1 before:bg-line after:h-px after:flex-1 after:bg-line">{t('ou')}</div>
          <form onSubmit={submit} className="space-y-4">
            <Field label={t('Adresse e-mail')}>
              {(id) => <input id={id} type="email" required autoComplete="email" className="field" value={email} onChange={(event) => setEmail(event.target.value)} />}
            </Field>
            <Field label={t('Mot de passe')}>
              {(id) => (
                <input
                  id={id} type="password" required minLength={mode === 'up' ? 8 : undefined} className="field"
                  autoComplete={mode === 'in' ? 'current-password' : 'new-password'}
                  value={password} onChange={(event) => setPassword(event.target.value)}
                />
              )}
            </Field>
            {error && <Notice tone="error">{error}</Notice>}
            {resetSent && <Notice>{t('Si un compte existe avec cette adresse, un e-mail vient de partir.')}</Notice>}
            <button type="submit" className="btn btn-main w-full" disabled={busy}>
              {busy ? <Spinner /> : mode === 'in' ? t('Se connecter') : t('Créer mon compte')}
            </button>
          </form>
          <div className="mt-5 flex flex-wrap justify-between gap-x-6 gap-y-1 text-[0.95rem]">
            <button type="button" className="py-2 font-semibold text-mojito hover:underline" onClick={() => setMode(mode === 'in' ? 'up' : 'in')}>
              {mode === 'in' ? t('Créer un compte') : t('J’ai déjà un compte')}
            </button>
            {mode === 'in' && (
              <button
                type="button" className="py-2 text-mist hover:text-ivory disabled:opacity-50" disabled={busy || !email.includes('@')}
                onClick={async () => setResetSent(await run(() => services.resetPassword(email.trim())))}
              >
                {t('Mot de passe oublié')}
              </button>
            )}
          </div>
          <p className="mt-5 border-t border-line pt-4 text-sm text-muted">
            <a className="underline hover:text-ivory" href="https://flipus.be/confidentialite" target="_blank" rel="noreferrer">{t('Confidentialité')}</a>
            {' · '}
            <a className="underline hover:text-ivory" href="https://flipus.be/conditions" target="_blank" rel="noreferrer">{t('Conditions')}</a>
          </p>
        </div>
        <div className="mt-6 lg:hidden"><LanguageSwitch /></div>
      </section>
    </div>
  );
}

function GoogleMark() {
  return (
    <svg viewBox="0 0 24 24" className="size-5" aria-hidden>
      <path fill="#4285F4" d="M22.6 12.2c0-.7-.1-1.4-.2-2H12v3.9h5.9a5 5 0 0 1-2.2 3.3v2.7h3.6c2.1-2 3.3-4.8 3.3-7.9z" />
      <path fill="#34A853" d="M12 23c3 0 5.500-1 7.300-2.700l-3.600-2.700c-1 .7-2.200 1-3.700 1-2.900 0-5.300-1.900-6.200-4.500H2.100v2.800A11 11 0 0 0 12 23z" />
      <path fill="#FBBC05" d="M5.800 14.100a6.600 6.600 0 0 1 0-4.200V7.100H2.100a11 11 0 0 0 0 9.800z" />
      <path fill="#EA4335" d="M12 5.400c1.600 0 3.100.6 4.200 1.600l3.200-3.200A11 11 0 0 0 2.100 7.100l3.700 2.800C6.700 7.300 9.100 5.400 12 5.400z" />
    </svg>
  );
}
