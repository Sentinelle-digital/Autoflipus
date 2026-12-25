import { services } from '@services';
import { Check } from 'lucide-react';
import { useEffect, useState } from 'react';
import { Notice, Spinner, useAction } from '../../components/ui';
import { FREE_STOCK, useSession } from '../../lib/context';
import { formatDate } from '../../lib/format';
import { t } from '../../lib/i18n';
import type { Entitlement } from '../../services/types';
import { Group, Row } from '../../components/rows';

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

export function PlanSection() {
  const { entitlement, vehicles } = useSession();
  const free = entitlement.plan === 'FREE';
  return (
    <>
      <section>
        <h2 className="text-xl font-semibold">{t('Forfait')}</h2>
        <p className="mt-1 text-mist">{planText(entitlement)}</p>
        <div className="panel mt-4 divide-y divide-line">
          {OFFERS.map(({ plan, name, price, perks }) => {
            const current = plan === entitlement.plan;
            return (
              <article key={plan} className="grid gap-x-6 gap-y-3 p-5 sm:grid-cols-[9rem_1fr_auto]">
                <div>
                  <h3 className="text-lg font-semibold">{t(name)}</h3>
                  <p className="font-display text-xl font-semibold whitespace-nowrap">{price}<span className="font-sans text-sm font-medium text-mist"> {t('/ mois')}</span></p>
                </div>
                <ul className="space-y-1 text-mist">
                  {perks.map((perk) => <li key={perk} className="flex gap-2"><Check className="mt-1 size-4 shrink-0" aria-hidden />{t(perk)}</li>)}
                </ul>
                <p className={`text-sm font-semibold sm:text-right ${current ? 'text-mojito' : 'text-muted'}`}>{current ? t('Ton forfait') : plan !== 'FREE' && t('Bientôt')}</p>
              </article>
            );
          })}
        </div>
      </section>
      {free && vehicles && (
        <Group title={t('Utilisation')}>
          <Row title={t('Voitures en stock')}><span className="font-semibold tabular-nums">{t('{count} sur {total}', { count: vehicles.length, total: FREE_STOCK })}</span></Row>
        </Group>
      )}
      {(free || entitlement.trialEndsAt) && <Reserve />}
    </>
  );
}

/** The same reservation as in the Android app. */
function Reserve() {
  const [status, setStatus] = useState<{ open: boolean; reserved: boolean }>();
  const { busy, error, run } = useAction();
  useEffect(() => {
    let on = true;
    services.proStatus().then((found) => on && setStatus(found), () => undefined);
    return () => {
      on = false;
    };
  }, []);
  if (!status || status.open) return null;
  return (
    <Group title={t('Ouverture de Pro')}>
      <Row
        title={status.reserved ? t('C’est réservé') : t('Réserver Pro')}
        text={status.reserved ? t('On te prévient à l’ouverture. Tu n’as rien à payer et tu n’es pas engagé.') : t('Sois prévenu à l’ouverture. Sans carte, sans engagement.')}
      >
        {!status.reserved && (
          <button type="button" className="btn btn-main" disabled={busy} onClick={async () => (await run(services.reservePro)) && setStatus({ ...status, reserved: true })}>
            {busy ? <Spinner /> : t('Réserver Pro')}
          </button>
        )}
      </Row>
      {error && <div className="p-5"><Notice tone="error">{error}</Notice></div>}
    </Group>
  );
}
