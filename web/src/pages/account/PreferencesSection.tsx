import { services } from '@services';
import { useId, useState } from 'react';
import { BrowserAlertsRow } from '../../components/BrowserAlertsRow';
import { LanguageSwitch } from '../../components/LanguageSwitch';
import { Notice, NumberField, useAction } from '../../components/ui';
import { useSession } from '../../lib/context';
import { t } from '../../lib/i18n';
import type { Settings } from '../../services/types';
import { Group, Row } from '../../components/rows';

const MARKETS = [['BE', 'Belgique'], ['NL', 'Pays-Bas'], ['LU', 'Luxembourg'], ['FR', 'France'], ['DE', 'Allemagne'], ['ES', 'Espagne']];

export function PreferencesSection() {
  const { settings, entitlement, go } = useSession();
  const { error, run } = useAction();
  const [saved, setSaved] = useState(false);
  const market = useId();
  const save = async (change: Partial<Settings>) => setSaved(await run(() => services.saveSettings({ ...settings, ...change })));
  return (
    <>
      <Group title={t('Achat et revente')} text={t('Flipus s’en sert pour calculer tes offres et tes marges, ici et sur ton téléphone.')}>
        <Row title={t('Tu revends en')} text={t('Le transport et le contrôle à l’arrivée s’ajoutent quand la voiture vient d’un autre pays.')}>
          <select id={market} aria-label={t('Tu revends en')} className="field w-48!" value={settings.defaultMarket} onChange={(event) => save({ defaultMarket: event.target.value })}>
            {MARKETS.map(([code, label]) => <option key={code} value={code}>{t(label)}</option>)}
          </select>
        </Row>
        <Row title={t('Ton objectif')} text={t('Entre 5 et 50 % du coût total. Elle fixe le prix d’achat conseillé sur chaque annonce.')}>
          <div className="w-48"><NumberField label={t('Marge visée')} unit="%" value={settings.targetMarginPercent} onSave={(value) => save({ targetMarginPercent: Math.min(50, Math.max(5, value ?? 15)) })} /></div>
        </Row>
      </Group>
      {error ? <Notice tone="error">{error}</Notice> : saved && <Notice>{t('Enregistré, ici et sur ton téléphone.')}</Notice>}

      <Group title={t('Affichage')}>
        <Row title={t('Langue')} text={t('Pour ce navigateur. L’appli suit la langue de ton téléphone.')}><LanguageSwitch /></Row>
      </Group>

      <Group title={t('Notifications')}>
        <Row title={t('Alertes de recherche')} text={t('Choisis lesquelles sont actives. Elles arrivent sur ton téléphone, dans l’appli Android.')}>
          <button type="button" className="btn btn-soft" onClick={() => go('/alertes')}>{t('Gérer mes alertes')}</button>
        </Row>
        {entitlement.plan !== 'FREE' && <BrowserAlertsRow />}
      </Group>
    </>
  );
}
