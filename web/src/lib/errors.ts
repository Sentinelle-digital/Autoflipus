import { t } from './i18n';

const TEXTS: Record<string, string> = {
  unreachable: 'Le serveur Flipus ne répond pas. Vérifie ta connexion et réessaie.',
  too_many_searches: 'Trop de recherches d’un coup. Réessaie dans une minute.',
  daily_searches_reached: 'Tes 5 recherches gratuites du jour sont faites. Le compteur repart demain.',
  plan_upgrade_required: 'Les alertes font partie du forfait Pro.',
  alert_limit_reached: 'Tu as atteint le nombre maximum d’alertes. Supprimes-en une d’abord.',
  alert_server_full: 'Le serveur d’alertes est complet pour le moment. Réessaie plus tard.',
  alert_rules_loading: 'Le serveur redémarre. Réessaie dans quelques secondes.',
  account_deletion_failed: 'La suppression ne s’est pas terminée. Réessaie, elle reprendra où elle s’est arrêtée.',
  notifications_refused: 'Les notifications n’ont pas été autorisées. Rien n’a changé.',
  push_failed: 'L’essai n’est pas parti. Coupe les alertes ici, puis réactive-les.',
  browser_unknown: 'Cet ordinateur n’est plus enregistré. Coupe les alertes ici, puis réactive-les.',
  browsers_unavailable: 'Le réglage n’a pas été enregistré. Réessaie dans un instant.',
  'messaging/token-subscribe-failed': 'Ton navigateur n’a pas pu s’inscrire aux notifications. Réessaie dans un instant.',
  sign_out_failed: 'Les appareils n’ont pas été déconnectés. Réessaie dans un instant.',
  'auth/credential-already-in-use': 'Ce compte Google sert déjà à un autre compte Flipus.',
  'auth/requires-recent-login': 'Par sécurité, déconnecte-toi, reconnecte-toi, puis recommence.',
  'auth/user-token-expired': 'Ta session est fermée. Reconnecte-toi.',
  'auth/invalid-credential': 'Adresse e-mail ou mot de passe incorrect.',
  'auth/wrong-password': 'Adresse e-mail ou mot de passe incorrect.',
  'auth/user-not-found': 'Adresse e-mail ou mot de passe incorrect.',
  'auth/invalid-email': 'Cette adresse e-mail n’est pas valable.',
  'auth/email-already-in-use': 'Un compte existe déjà avec cette adresse. Connecte-toi.',
  'auth/weak-password': 'Choisis un mot de passe plus long.',
  'auth/password-does-not-meet-requirements': 'Choisis un mot de passe plus long.',
  'auth/too-many-requests': 'Trop d’essais. Attends quelques minutes.',
  'auth/network-request-failed': 'Pas de connexion internet.',
  'auth/popup-blocked': 'Le navigateur a bloqué la fenêtre Google. Autorise-la puis réessaie.',
  'auth/user-mismatch': 'Ce n’est pas le compte connecté ici.',
};
const CANCELLED = ['auth/popup-closed-by-user', 'auth/cancelled-popup-request', 'auth/user-cancelled'];

export const errorCode = (error: unknown) => String((error as { code?: unknown } | null)?.code ?? '');

/** Text for the person, or undefined when they cancelled themselves. */
export function errorText(error: unknown): string | undefined {
  const code = errorCode(error);
  if (CANCELLED.includes(code)) return undefined;
  return t(TEXTS[code] ?? 'Ça n’a pas marché. Réessaie dans un instant.');
}
