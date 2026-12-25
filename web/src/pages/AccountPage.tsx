import { services } from '@services';
import { LogOut } from 'lucide-react';
import { Avatar, Notice, useAction } from '../components/ui';
import { ACCOUNT_PATHS, useSession, type AccountPath } from '../lib/context';
import { t } from '../lib/i18n';
import { PLAN_NAMES } from '../lib/plans';
import { DataSection } from './account/DataSection';
import { PlanSection } from './account/PlanSection';
import { PreferencesSection } from './account/PreferencesSection';
import { ProfileSection } from './account/ProfileSection';
import { SecuritySection } from './account/SecuritySection';

const LABELS: Record<AccountPath, string> = {
  '/compte': 'Profil',
  '/compte/preferences': 'Préférences',
  '/compte/forfait': 'Forfait',
  '/compte/securite': 'Sécurité',
  '/compte/donnees': 'Tes données',
};
const SECTIONS: Record<AccountPath, () => React.ReactNode> = {
  '/compte': ProfileSection,
  '/compte/preferences': PreferencesSection,
  '/compte/forfait': PlanSection,
  '/compte/securite': SecuritySection,
  '/compte/donnees': DataSection,
};

/** On a phone the tabs run past the edge: the open one comes into view. */
const showTab = (tab: HTMLAnchorElement | null) => tab?.parentElement?.scrollTo({ left: tab.offsetLeft - 16 });

export function AccountPage({ path }: { path: AccountPath }) {
  const { account, entitlement, settings, go } = useSession();
  const { error, run } = useAction();
  const name = settings.displayName || account.name || account.email;
  const Section = SECTIONS[path];
  return (
    <>
      <header className="mb-8 flex flex-wrap items-center gap-x-5 gap-y-4">
        <Avatar large name={name} photoUrl={account.photoUrl} />
        <div className="min-w-0 flex-1">
          <h1 className="truncate text-2xl font-semibold md:text-3xl">{name}</h1>
          <p className="truncate text-mist">{account.email} · {t(PLAN_NAMES[entitlement.plan])}</p>
        </div>
        <button type="button" className="btn btn-soft max-sm:px-3.5!" aria-label={t('Se déconnecter')} onClick={() => run(services.signOut)}><LogOut className="size-4" aria-hidden /><span className="max-sm:hidden">{t('Se déconnecter')}</span></button>
      </header>
      {error && <div className="mb-6"><Notice tone="error">{error}</Notice></div>}

      <div className="grid grid-cols-1 gap-8 lg:grid-cols-[12rem_minmax(0,46rem)] lg:gap-12">
        <nav aria-label={t('Compte')} className="-mx-4 relative flex gap-1 overflow-x-auto border-b border-line px-4 [scrollbar-width:none] lg:mx-0 lg:flex-col lg:border-0 lg:px-0">
          {ACCOUNT_PATHS.map((target) => (
            <a
              key={target} ref={target === path ? showTab : undefined} href={target} aria-current={target === path ? 'page' : undefined}
              onClick={(event) => {
                if (event.ctrlKey || event.metaKey || event.shiftKey) return;
                event.preventDefault();
                go(target);
              }}
              className={`shrink-0 px-3 py-3 font-medium whitespace-nowrap lg:rounded-[0.625rem] lg:py-2.5 ${
                target === path ? 'text-ivory max-lg:shadow-[inset_0_-2px] max-lg:shadow-ivory lg:bg-white/7' : 'text-muted hover:text-ivory'
              }`}
            >
              {t(LABELS[target])}
            </a>
          ))}
        </nav>
        <div className="space-y-10"><Section /></div>
      </div>
    </>
  );
}
