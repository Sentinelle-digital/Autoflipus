import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import fs from 'fs';
import path from 'path';
import {defineConfig} from 'vite';
import {NL} from './src/lib/nl';

// Le téléchargement est public. ANDROID_OPEN=0 le referme.
const ANDROID_OPEN = process.env.ANDROID_OPEN !== '0';

const PAGE_TITLES: Record<string, string> = {
  marches: 'Pays et import',
  produit: 'Comment ça marche',
  tarifs: 'Tarifs',
  faq: 'Questions',
  contact: 'Contact',
  confidentialite: 'Confidentialité',
  'mentions-legales': 'Mentions légales',
  conditions: 'Conditions d’utilisation',
  ...(ANDROID_OPEN ? {telecharger: 'Télécharger'} : {}),
};

const SITE = 'https://flipus.be';
const HOME_TITLE = 'Flipus – Connaissez votre marge avant d’acheter';
const DESCRIPTION =
  'Trouvez des voitures dans neuf pays, comptez tous les frais et voyez ce qu’il vous restera vraiment. Gratuit sur Android.';
const DESCRIPTION_NL =
  'Vind auto’s in negen landen, tel alle kosten mee en zie wat je echt overhoudt. Gratis op Android.';
const APP_DESCRIPTION =
  "Application d'achat-revente de voitures : recherche dans neuf pays, calcul de marge, radar anti-arnaque, négociation et suivi de stock.";
const APP_DESCRIPTION_NL =
  "App om auto's te kopen en te verkopen: zoeken in negen landen, margeberekening, radar tegen oplichting, onderhandelen en voorraad beheren.";

function pageUrl(page: string, lang: 'fr' | 'nl'): string {
  return `${SITE}/${lang === 'nl' ? 'nl/' : ''}${page}`;
}

function alternates(page: string, tag: string, indent: string): string {
  return [
    ['fr', pageUrl(page, 'fr')],
    ['nl', pageUrl(page, 'nl')],
    ['x-default', pageUrl(page, 'fr')],
  ]
    .map(([lang, url]) => `${indent}<${tag} rel="alternate" hreflang="${lang}" href="${url}" />`)
    .join('\n');
}

function localizeHtml(html: string, page: string, lang: 'fr' | 'nl'): string {
  const french = page ? `${PAGE_TITLES[page]} – Flipus` : HOME_TITLE;
  const title = lang === 'nl' ? NL[french] : french;
  if (!title || !html.includes(HOME_TITLE) || !html.includes(DESCRIPTION) || !html.includes(APP_DESCRIPTION)) {
    throw new Error(`Titre ou description à revoir pour « ${french} » (${lang})`);
  }
  const head =
    `    <link rel="canonical" href="${pageUrl(page, lang)}" />\n` +
    `${alternates(page, 'link', '    ')}\n` +
    `    <meta property="og:url" content="${pageUrl(page, lang)}" />\n  </head>`;
  let out = html.replaceAll(HOME_TITLE, title).replace('  </head>', head);
  if (lang === 'nl') {
    out = out
      .replace('<html lang="fr">', '<html lang="nl">')
      .replaceAll(DESCRIPTION, DESCRIPTION_NL)
      .replace(APP_DESCRIPTION, APP_DESCRIPTION_NL)
      .replace('content="fr_BE"', 'content="nl_BE"');
  }
  return out;
}

export default defineConfig(() => {
  return {
    define: {__ANDROID_OPEN__: JSON.stringify(ANDROID_OPEN)},
    plugins: [
      react(),
      tailwindcss(),
      // Copies src/assets into dist/ so root-relative URLs like
      // "/src/assets/images/..." (e.g. generate_image output) still resolve
      // in production builds. Do not remove.
      {
        name: 'copy-unbundled-src-assets',
        apply: 'build',
        closeBundle(error?: Error): void {
          if (error) {
            return;
          }
          const distDir = path.resolve(__dirname, 'dist');
          const srcAssets = path.resolve(__dirname, 'src/assets');
          const distAssets = path.resolve(distDir, 'src/assets');
          if (fs.existsSync(distDir) && fs.existsSync(srcAssets)) {
            fs.cpSync(srcAssets, distAssets, {recursive: true, force: true});
          }
          // Un fichier HTML par page et par langue, pour que chaque lien direct
          // ait son titre, sa langue et le lien vers l'autre version.
          const html = fs.readFileSync(path.join(distDir, 'index.html'), 'utf8');
          fs.mkdirSync(path.join(distDir, 'nl'), {recursive: true});
          const pages = ['', ...Object.keys(PAGE_TITLES)];
          for (const page of pages) {
            fs.writeFileSync(path.join(distDir, `${page || 'index'}.html`), localizeHtml(html, page, 'fr'));
            fs.writeFileSync(path.join(distDir, 'nl', `${page || 'index'}.html`), localizeHtml(html, page, 'nl'));
          }
          const urls = pages.flatMap((page) =>
            (['fr', 'nl'] as const).map(
              (lang) => `  <url>\n    <loc>${pageUrl(page, lang)}</loc>\n${alternates(page, 'xhtml:link', '    ')}\n  </url>`,
            ),
          );
          fs.writeFileSync(
            path.join(distDir, 'sitemap.xml'),
            '<?xml version="1.0" encoding="UTF-8"?>\n' +
              '<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9" xmlns:xhtml="http://www.w3.org/1999/xhtml">\n' +
              `${urls.join('\n')}\n</urlset>\n`,
          );
        },
      },
    ],
    // Pre-bundle pre-installed React hook libraries at boot so lazy discovery
    // with HMR disabled cannot split React across mismatched .vite/deps hashes.
    optimizeDeps: {
      include: ['react', 'react-dom', 'react-dom/client', 'lucide-react'],
    },
    resolve: {
      dedupe: ['react', 'react-dom'],
      alias: {
        '@': path.resolve(__dirname, '.'),
      },
    },
    server: {
      // HMR is disabled in AI Studio via DISABLE_HMR env var.
      // Do not modify—file watching is disabled to prevent flickering during agent edits.
      hmr: process.env.DISABLE_HMR !== 'true',
      // Disable file watching when DISABLE_HMR is true to save CPU during agent edits.
      watch: process.env.DISABLE_HMR === 'true' ? null : {},
    },
  };
});
