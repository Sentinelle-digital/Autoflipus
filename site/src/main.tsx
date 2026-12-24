import {createRoot} from 'react-dom/client';
import App from './App.tsx';
import '@fontsource-variable/manrope';
import '@fontsource-variable/dm-sans';
import './index.css';
import { LANG, localPath } from './lib/i18n';

document.documentElement.lang = LANG;

// Première visite avec un navigateur en néerlandais : on ouvre la page
// néerlandaise. Le lien FR du menu ramène au français sans être redirigé.
const fromThisSite = document.referrer.startsWith(window.location.origin);
if (LANG === 'fr' && !fromThisSite && /^nl\b/i.test(navigator.language)) {
  window.location.replace(
    localPath(window.location.pathname, 'nl') + window.location.search + window.location.hash,
  );
} else {
  createRoot(document.getElementById('root')!).render(<App />);
}
