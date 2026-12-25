import { services } from '@services';
import { Bell, ExternalLink, Lock, Smartphone, Trash2 } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { CarPhoto, Empty, Notice, PageTitle, Spinner, useAction } from '../components/ui';
import { useSession } from '../lib/context';
import { euro, formatDate, km, safeUrl } from '../lib/format';
import { t } from '../lib/i18n';
import type { Alert, AlertEvent } from '../services/types';

const details = (alert: Alert) =>
  [
    alert.countries.join(' + '),
    alert.min_price && t('dès {price}', { price: euro(alert.min_price) }),
    alert.max_price && t('jusqu’à {price}', { price: euro(alert.max_price) }),
    alert.min_year && t('depuis {year}', { year: alert.min_year }),
    alert.max_mileage_km && t('max. {km}', { km: km(alert.max_mileage_km) }),
    alert.fuel && t(alert.fuel),
    alert.gearbox && t(alert.gearbox),
  ].filter(Boolean).join(' · ');

export function AlertsPage() {
  const { entitlement, go } = useSession();
  const [alerts, setAlerts] = useState<Alert[]>();
  const [events, setEvents] = useState<AlertEvent[]>([]);
  const { error, run } = useAction();
  const free = entitlement.plan === 'FREE';

  const load = useCallback(() => run(async () => {
    const [rules, found] = await Promise.all([services.alerts(), services.alertEvents()]);
    setAlerts(rules);
    setEvents(found);
  }), []);
  useEffect(() => {
    if (!free) void load();
  }, [free, load]);
  const change = (action: () => Promise<void>) => run(async () => {
    await action();
    setAlerts(await services.alerts());
  });

  if (free) {
    return (
      <>
        <PageTitle title={t('Alertes')} />
        <Empty icon={<Lock className="size-6" />} title={t('Sois prévenu avant les autres')} text={t('Avec Pro, le serveur surveille les sites pour toi et prévient ton téléphone dès qu’une annonce te correspond.')}>
          <button type="button" className="btn btn-main" onClick={() => go('/compte')}>{t('Voir les forfaits')}</button>
        </Empty>
      </>
    );
  }
  return (
    <>
      <PageTitle title={t('Alertes')} />
      {error && <div className="mb-4 space-y-3"><Notice tone="error">{error}</Notice>{!alerts && <button type="button" className="btn btn-soft" onClick={load}>{t('Réessayer')}</button>}</div>}
      {!alerts && !error && <div className="grid h-60 place-items-center text-mojito" role="status" aria-label={t('Chargement')}><Spinner /></div>}
      {alerts?.length === 0 && (
        <Empty icon={<Bell className="size-6" />} title={t('Aucune alerte')} text={t('Fais une recherche, puis touche « M’alerter ».')}>
          <button type="button" className="btn btn-main" onClick={() => go('/recherche')}>{t('Faire une recherche')}</button>
        </Empty>
      )}
      {!!alerts?.length && (
        <>
          <p className="mb-4 flex items-center gap-3 text-mist"><Smartphone className="size-5 shrink-0 text-mojito" aria-hidden />{t('Les notifications arrivent sur ton téléphone, dans l’appli Flipus.')}</p>
          <ul className="panel divide-y divide-line">
            {alerts.map((alert) => (
              <li key={alert.id} className="flex items-center gap-4 p-4">
                <div className="min-w-0 flex-1">
                  <p className="truncate font-semibold">{alert.name}</p>
                  <p className="text-sm text-mist">{details(alert)}</p>
                </div>
                <button
                  type="button" role="switch" aria-checked={alert.enabled} aria-label={alert.name}
                  onClick={() => change(() => services.setAlert(alert.id, !alert.enabled))}
                  className={`flex h-8 w-14 shrink-0 items-center rounded-full p-1 transition-colors ${alert.enabled ? 'justify-end bg-mojito' : 'bg-white/15'}`}
                >
                  <span className="size-6 rounded-full bg-obsidian" />
                </button>
                <button type="button" className="grid size-11 shrink-0 place-items-center rounded-full text-muted hover:bg-white/8 hover:text-coral" aria-label={t('Supprimer {name}', { name: alert.name })} onClick={() => change(() => services.deleteAlert(alert.id))}>
                  <Trash2 className="size-5" aria-hidden />
                </button>
              </li>
            ))}
          </ul>
        </>
      )}
      {events.length > 0 && (
        <section className="mt-8">
          <h2 className="mb-3 text-xl font-bold">{t('Dernières trouvailles')}</h2>
          <ul className="panel divide-y divide-line">
            {events.map((event) => (
              <li key={event.id}>
                <a href={safeUrl(event.listing_url)} target="_blank" rel="noreferrer" className="flex items-center gap-4 p-4 hover:bg-white/4">
                  <CarPhoto url={event.image_url ?? undefined} className="h-16 w-24 shrink-0 rounded-lg" />
                  <span className="min-w-0 flex-1">
                    <span className="block truncate font-semibold">{event.title}</span>
                    <span className="text-sm text-muted">{[event.year, event.mileage_km && km(event.mileage_km), formatDate(event.created_at)].filter(Boolean).join(' · ')}</span>
                  </span>
                  {event.price != null && <span className="font-bold tabular-nums">{euro(event.price)}</span>}
                  <ExternalLink className="size-4 shrink-0 text-muted" aria-hidden />
                </a>
              </li>
            ))}
          </ul>
        </section>
      )}
    </>
  );
}
