import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import fs from 'fs';
import path from 'path';
import {defineConfig} from 'vite';

const PAGE_TITLES: Record<string, string> = {
  marches: 'Marchés européens &amp; Import-Export',
  produit: 'Produit &amp; 7 modules interactifs',
  ia: 'Intelligence artificielle Gemini',
  tarifs: 'Tarifs',
  faq: 'Profils &amp; FAQ',
  contact: 'Contact',
  confidentialite: 'Politique de confidentialité',
  'mentions-legales': 'Mentions légales',
  conditions: 'Conditions d’utilisation',
};

export default defineConfig(() => {
  return {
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
