import { services } from '@services';
import { Bell, CarFront, CircleUserRound, IdCard, MailWarning, Search } from 'lucide-react';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { Spinner, useAction } from './components/ui';
import { SessionContext, type Page, type Session } from './lib/context';
import { t } from './lib/i18n';
import { NO_FILTERS, type Filters } from './lib/search';
import type { Expense, Vehicle } from './lib/vehicle';
import { AccountPage } from './pages/AccountPage';
import { AlertsPage } from './pages/AlertsPage';
import { PlatePage } from './pages/PlatePage';
import { SearchPage } from './pages/SearchPage';
import { SignInPage } from './pages/SignInPage';
import { StockPage } from './pages/StockPage';
import type { Account, Entitlement, Settings } from './services/types';

const NAV: { page: Page; label: string; icon: typeof Search }[] = [
  { page: '/', label: 'Recherche', icon: Search },
  { page: '/stock', label: 'Stock', icon: CarFront },
  { page: '/alertes', label: 'Alertes', icon: Bell },
  { page: '/plaque', label: 'Plaque', icon: IdCard },
  { page: '/compte', label: 'Compte', icon: CircleUserRound },
];

const pageOf = (path: string): Page => NAV.find((item) => item.page === path)?.page ?? '/';

function usePage(): [Page, (page: Page) => void] {
  const [page, setPage] = useState(() => pageOf(location.pathname));
  useEffect(() => {
    const back = () => setPage(pageOf(location.pathname));
    window.addEventListener('popstate', back);
    return () => window.removeEventListener('popstate', back);
  }, []);
  const go = useCallback((next: Page) => {
    if (location.pathname !== next) history.pushState(null, '', next + location.search);
    setPage(next);
    window.scrollTo(0, 0);
  }, []);
  return [page, go];
}

export function App() {
  const [account, setAccount] = useState<Account | null>();
  useEffect(() => services.watchAccount(setAccount), []);
  if (account === undefined) {
    return <div className="grid min-h-dvh place-items-center text-mojito" role="status" aria-label={t('Chargement')}><Spinner /></div>;
  }
  // The key drops everything on screen when another account signs in.
  return account ? <Home key={account.uid} account={account} /> : <SignInPage />;
}

function Home({ account }: { account: Account }) {
  const [page, go] = usePage();
  const [entitlement, setEntitlement] = useState<Entitlement>();
  const [settings, setSettings] = useState<Settings>({ displayName: '', defaultMarket: 'BE', targetMarginPercent: 15 });
  const [vehicles, setVehicles] = useState<Vehicle[]>();
  const [stockError, setStockError] = useState(false);
  const [expenses, setExpenses] = useState<Expense[]>([]);
  const [filters, setFilters] = useState<Filters>(NO_FILTERS);

  const reloadEntitlement = useCallback(async () => {
    try {
      setEntitlement(await services.entitlement());
    } catch {
      setEntitlement((known) => known ?? { plan: 'FREE' });
    }
  }, []);
  useEffect(() => {
    void reloadEntitlement();
    const stops = [
      services.watchSettings(setSettings),
      services.watchVehicles(setVehicles, () => setStockError(true)),
      services.watchExpenses(setExpenses),
    ];
    return () => stops.forEach((stop) => stop());
  }, [reloadEntitlement]);

  const session = useMemo<Session | undefined>(
    () => entitlement && {
      account, entitlement, reloadEntitlement, settings, vehicles, stockError, expenses, filters, setFilters, go,
    },
    [account, entitlement, reloadEntitlement, settings, vehicles, stockError, expenses, filters, go],
  );

  return (
    <div className="min-h-dvh md:grid md:grid-cols-[15rem_1fr]">
      <aside className="sticky top-0 hidden h-dvh flex-col border-r border-line px-4 py-6 md:flex">
        <img src="/logo-flipus.webp" alt="Flipus" width={400} height={194} className="mb-8 ml-2 h-14 w-auto self-start" />
        <Navigation page={page} go={go} />
      </aside>
      <main className="mx-auto w-full max-w-6xl px-4 pt-5 pb-28 md:px-10 md:py-10">
        <img src="/logo-flipus.webp" alt="Flipus" width={400} height={194} className="mb-5 h-10 w-auto md:hidden" />
        {session ? (
          <SessionContext value={session}>
            {entitlement?.needsEmail && <VerifyEmail />}
            {/* Search stays mounted: its results are still there after a look at the stock. */}
            <div hidden={page !== '/'}><SearchPage /></div>
            {page === '/stock' && <StockPage />}
            {page === '/alertes' && <AlertsPage />}
            {page === '/plaque' && <PlatePage />}
            {page === '/compte' && <AccountPage />}
          </SessionContext>
        ) : (
          <div className="grid h-60 place-items-center text-mojito" role="status" aria-label={t('Chargement')}><Spinner /></div>
        )}
      </main>
      <div className="fixed inset-x-0 bottom-0 z-30 border-t border-line bg-obsidian/90 pb-[env(safe-area-inset-bottom)] backdrop-blur-xl md:hidden">
        <Navigation page={page} go={go} />
      </div>
    </div>
  );
}

function Navigation({ page, go }: { page: Page; go: (page: Page) => void }) {
  return (
    <nav aria-label={t('Navigation principale')} className="grid grid-cols-5 md:flex md:flex-col md:gap-1">
      {NAV.map(({ page: target, label, icon: Icon }) => (
        <a
          key={target}
          href={target}
          aria-current={page === target ? 'page' : undefined}
          onClick={(event) => {
            if (event.ctrlKey || event.metaKey || event.shiftKey) return;
            event.preventDefault();
            go(target);
          }}
          className={`flex flex-col items-center gap-1 py-2.5 text-xs font-semibold transition-colors md:flex-row md:gap-3 md:rounded-xl md:px-3 md:text-base ${
            page === target ? 'text-mojito md:bg-mojito/10' : 'text-mist hover:text-ivory md:hover:bg-white/5'
          }`}
        >
          <Icon className="size-[1.35rem]" aria-hidden />
          {t(label)}
        </a>
      ))}
    </nav>
  );
}

function VerifyEmail() {
  const [sent, setSent] = useState(false);
  const { busy, error, run } = useAction();
  return (
    <div className="panel mb-6 flex flex-wrap items-center gap-4 p-4">
      <MailWarning className="size-6 shrink-0 text-amber" aria-hidden />
      <p className="min-w-56 flex-1 text-mist">
        {error ?? (sent
          ? t('E-mail envoyé. Ouvre le lien reçu, puis reviens ici.')
          : t('Confirme ton adresse e-mail pour recevoir tes jours Pro gratuits.'))}
      </p>
      <button type="button" className="btn btn-soft" disabled={busy} onClick={async () => setSent(await run(services.sendVerification))}>
        {t('Renvoyer l’e-mail')}
      </button>
      <VerifiedButton />
    </div>
  );
}

function VerifiedButton() {
  const { busy, run } = useAction();
  return (
    <SessionContext.Consumer>
      {(session) => (
        <button
          type="button"
          className="btn btn-main"
          disabled={busy}
          onClick={() => run(async () => {
            await services.refreshAccount();
            await session?.reloadEntitlement();
          })}
        >
          {t('C’est confirmé')}
        </button>
      )}
    </SessionContext.Consumer>
  );
}
