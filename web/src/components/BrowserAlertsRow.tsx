import { services } from '@services';
import { useState } from 'react';
import { t } from '../lib/i18n';
import type { BrowserAlerts } from '../services/types';
import { Row } from './rows';
import { Notice, Switch, useAction } from './ui';

const TEXTS: Record<BrowserAlerts, string> = {
  off: 'Une notification s’affiche ici dès qu’une annonce te correspond, même si Flipus est fermé.',
  on: 'Actives. Ton navigateur doit être ouvert.',
  blocked: 'Bloquées par ton navigateur. Autorise les notifications pour app.flipus.be dans ses réglages, puis recharge la page.',
  unsupported: 'Ce navigateur ne sait pas afficher les alertes.',
  phone: 'Sur Android, les alertes arrivent dans l’appli Flipus.',
};

export function BrowserAlertsRow() {
  const [state, setState] = useState(services.browserAlerts);
  const [tested, setTested] = useState(false);
  const { busy, error, run } = useAction();
  const title = t('Alertes sur cet ordinateur');
  const change = async () => {
    setTested(false);
    await run(() => services.setBrowserAlerts(state !== 'on'));
    setState(services.browserAlerts());
  };
  return (
    <div>
      <Row title={title} text={t(TEXTS[state])}>
        {state === 'on' && (
          <button type="button" className="btn btn-soft" disabled={busy} onClick={async () => setTested(await run(services.testBrowserAlerts))}>{t('Envoyer un essai')}</button>
        )}
        {(state === 'on' || state === 'off') && <Switch label={title} on={state === 'on'} disabled={busy} onChange={change} />}
      </Row>
      {(error || tested) && (
        <div className="px-5 pb-5">
          {error ? <Notice tone="error">{error}</Notice> : <Notice>{t('Essai envoyé. Il s’affiche dans quelques secondes.')}</Notice>}
        </div>
      )}
    </div>
  );
}
