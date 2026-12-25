import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import { fileURLToPath } from 'node:url';
import { defineConfig } from 'vitest/config';

// `--mode demo` swaps Firebase and the server for made-up data, to look at the screens offline.
export default defineConfig(({ mode }) => ({
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: {
      '@services': fileURLToPath(
        new URL(mode === 'demo' ? './src/services/demo.ts' : './src/services/live.ts', import.meta.url),
      ),
    },
  },
  // No file turned into a data: address, which the Content-Security-Policy refuses.
  build: { outDir: mode === 'demo' ? 'dist-demo' : 'dist', assetsInlineLimit: 0, chunkSizeWarningLimit: 1000 },
  test: { environment: 'node' },
}));
