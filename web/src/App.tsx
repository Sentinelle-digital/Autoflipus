import { services } from '@services';
import { Bell, CarFront, IdCard, LayoutGrid, MailWarning, Search, Settings2 } from 'lucide-react';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { Avatar, Spinner, useAction } from './components/ui';
import { ACCOUNT_PATHS, SessionContext, type AccountPath, type Page, type Session } from './lib/context';
import { toCars, type Group } from './lib/cars';
import { t } from './lib/i18n';
import { PLAN_NAMES } from './lib/plans';
import { NO_FILTERS, type Filters } from './lib/search';
import type { Expense, Vehicle } from './lib/vehicle';
import { AccountPage } from './pages/AccountPage';
import { AlertsPage } from './pages/AlertsPage';
import { DashboardPage } from './pages/DashboardPage';
import { PlatePage } from './pages/PlatePage';
import { SearchPage } from './pages/SearchPage';
import { SignInPage } from './pages/SignInPage';
import { StockPage } from './pages/StockPage';
import type { Account, Entitlement, Settings } from './services/types';

const NAV: { page: Page; label: string; icon: typeof Search }[] = [
  { page: '/', label: 'Accueil', icon: LayoutGrid },
  { page: '/recherche', label: 'Recherche', icon: Search },
  { page: '/stock', label: 'Stock', icon: CarFront },
  { page: '/alertes', label: 'Alertes', icon: Bell },
  { page: '/plaque', label: 'Plaque', icon: IdCard },
  { page: '/compte', label: 'Compte', icon: Settings2 },
];

const PAGES: Page[] = [...NAV.map((item) => item.page), ...ACCOUNT_PATHS];
const pageOf = (path: string): Page => PAGES.find((page) => page === path) ?? '/';
/** The entry of the menu a page belongs to. */
const sectionOf = (page: Page): Page => (page.startsWith('/compte') ? '/compte' : page);

const isAccount = (page: Page): page is AccountPath => sectionOf(page) === '/compte';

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
  const [wanted, setWanted] = useState<Filters>();
  const [stockGroup, setStockGroup] = useState<Group>();
  const cars = useMemo(() => vehicles && toCars(vehicles, expenses), [vehicles, expenses]);
  const startSearch = useCallback((next: Filters) => {
    setWanted({ ...next });
    go('/recherche');
  }, [go]);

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

  const name = settings.displayName || account.name || account.email;
  const paid = entitlement && entitlement.plan !== 'FREE';
  useEffect(() => {
    // Not worth a message: the next visit tries again, and the alerts page shows the state.
    if (paid) services.renewBrowserAlerts().catch(() => undefined);
  }, [paid]);

  const session = useMemo<Session | undefined>(
    () => entitlement && {
      account, entitlement, reloadEntitlement, settings, vehicles, stockError, expenses, cars,
      stockGroup, setStockGroup, filters, setFilters, wanted, startSearch, go,
    },
    [account, entitlement, reloadEntitlement, settings, vehicles, stockError, expenses, cars, stockGroup, filters, wanted, startSearch, go],
  );

  return (
    <div className="min-h-dvh lg:grid lg:grid-cols-[15.5rem_minmax(0,1fr)]">
      <aside className="sticky top-0 hidden h-dvh flex-col border-r border-line px-4 py-7 lg:flex">
        <img src="/logo-flipus.webp" alt="Flipus" width={400} height={194} className="mb-9 ml-3 h-13 w-auto self-start" />
        <Navigation page={sectionOf(page)} go={go} />
        <button type="button" onClick={() => go('/compte')} className="mt-auto flex items-center gap-3 rounded-[0.625rem] border-t border-line px-3 pt-5 pb-1 text-left">
          <Avatar name={name} photoUrl={account.photoUrl} />
          <span className="min-w-0">
            <span className="block truncate font-semibold">{name}</span>
            <span className="block text-sm text-muted">{entitlement && t(PLAN_NAMES[entitlement.plan])}</span>
          </span>
        </button>
      </aside>
      <main className="mx-auto w-full max-w-[84rem] px-4 pt-4 pb-28 sm:px-6 lg:px-10 lg:py-9">
        <div className="mb-6 flex items-center justify-between lg:hidden">
          <img src="/logo-flipus.webp" alt="Flipus" width={400} height={194} className="h-10 w-auto" />
          <button type="button" onClick={() => go('/compte')} aria-label={t('Compte')}><Avatar name={name} photoUrl={account.photoUrl} /></button>
        </div>
        {session ? (
          <SessionContext value={session}>
            {entitlement?.needsEmail && <VerifyEmail />}
            {/* Search stays mounted: its results are still there after a look at the stock. */}
            <div hidden={page !== '/recherche'}><SearchPage /></div>
            {page === '/' && <DashboardPage />}
            {page === '/stock' && <StockPage />}
            {page === '/alertes' && <AlertsPage />}
            {page === '/plaque' && <PlatePage />}
            {isAccount(page) && <AccountPage path={page} />}
          </SessionContext>
        ) : (
          <div className="grid h-60 place-items-center text-mojito" role="status" aria-label={t('Chargement')}><Spinner /></div>
        )}
      </main>
      <div className="fixed inset-x-0 bottom-0 z-30 border-t border-line bg-obsidian/90 pb-[env(safe-area-inset-bottom)] backdrop-blur-xl lg:hidden">
        <Navigation page={sectionOf(page)} go={go} />
      </div>
    </div>
  );
}

function Navigation({ page, go }: { page: Page; go: (page: Page) => void }) {
  return (
    <nav aria-label={t('Navigation principale')} className="grid grid-cols-5 lg:flex lg:flex-col lg:gap-1">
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
          className={`flex flex-col items-center gap-1 py-2.5 text-xs font-medium transition-colors lg:flex-row lg:gap-3 lg:rounded-[0.625rem] lg:px-3 lg:text-base ${
            // On a phone the account opens from the top of the page.
            target === '/compte' ? 'max-lg:hidden' : ''
          } ${page === target ? 'text-ivory lg:bg-white/7' : 'text-muted hover:text-ivory'}`}
        >
          <Icon className="size-[1.35rem]" strokeWidth={1.6} aria-hidden />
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
