import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  root: 'src/renderer',
  base: './',
  plugins: [
    react(),
    {
      // Только для dev-сервера: Vite вставляет стили через <style> и держит HMR по WebSocket.
      // В прод-сборке остаётся строгий CSP из index.html.
      name: 'dev-csp',
      apply: 'serve',
      transformIndexHtml: (html) =>
        html.replace("style-src 'self'", "style-src 'self' 'unsafe-inline'").replace("connect-src 'none'", "connect-src ws://localhost:5173"),
    },
  ],
  define: {
    // config.ts общий для main и renderer; в renderer мок-режим определяется через app.info().
    'process.env.ARBUZIK_DEMO': JSON.stringify(process.env.ARBUZIK_DEMO ?? ''),
    'process.env.ARBUZIK_MS_CLIENT_ID': JSON.stringify(process.env.ARBUZIK_MS_CLIENT_ID ?? ''),
    'process.env.ARBUZIK_MANIFEST_PUBLIC_KEY': JSON.stringify(process.env.ARBUZIK_MANIFEST_PUBLIC_KEY ?? ''),
  },
  build: {
    outDir: '../../dist/renderer',
    emptyOutDir: true,
    target: 'chrome130',
    assetsInlineLimit: 0, // шрифты и видео — отдельными файлами (CSP: font-src 'self')
    chunkSizeWarningLimit: 1500,
  },
  // Плашки рангов и силуэты брони берём из соседней папки client-mod (lib/modArt.ts).
  server: { port: 5173, strictPort: true, fs: { allow: ['..'] } },
});
