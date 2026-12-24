import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import fs from 'fs';
import path from 'path';
import {defineConfig} from 'vite';

// ANDROID_OPEN=1 ouvre le téléchargement de l'application au public.
const ANDROID_OPEN = process.env.ANDROID_OPEN === '1';

const PAGE_TITLES: Record<string, string> = {
  marches: 'Pays et import',
  produit: 'Démo',
  ia: 'Assistant IA',
  tarifs: 'Tarifs',
  faq: 'Questions',
  contact: 'Contact',
  confidentialite: 'Confidentialité',
  'mentions-legales': 'Mentions légales',
  conditions: 'Conditions d’utilisation',
  ...(ANDROID_OPEN ? {telecharger: 'Télécharger'} : {}),
};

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
          if (ANDROID_OPEN) {
            const sitemap = path.join(distDir, 'sitemap.xml');
            const entry =
              '  <url>\n    <loc>https://flipus.be/telecharger</loc>\n' +
              '    <changefreq>weekly</changefreq>\n    <priority>0.9</priority>\n  </url>\n';
            fs.writeFileSync(
              sitemap,
              fs.readFileSync(sitemap, 'utf8').replace('</urlset>', `${entry}</urlset>`),
            );
          }
          // One HTML file per page, so direct links get their own title.
          const html = fs.readFileSync(path.join(distDir, 'index.html'), 'utf8');
          for (const [page, title] of Object.entries(PAGE_TITLES)) {
            fs.writeFileSync(
              path.join(distDir, `${page}.html`),
              html.replace(/<title>.*?<\/title>/, `<title>${title} – Flipus</title>`),
            );
          }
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
