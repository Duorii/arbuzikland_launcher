// Сборка main и preload в один файл каждый (preload в sandbox не может require локальные модули).
import { build } from 'esbuild';

const watch = process.argv.includes('--watch');
const common = {
  bundle: true,
  platform: 'node',
  target: 'node22',
  format: 'cjs',
  sourcemap: watch ? 'inline' : false,
  minify: !watch,
  external: ['electron', 'electron-updater'],
  define: {
    'process.env.NODE_ENV': JSON.stringify(watch ? 'development' : 'production'),
    // Демо-сборка для показа: ARBUZIK_DEMO_BUILD=1 npm run dist:win → мок-данные зашиты в exe.
    ...(process.env.ARBUZIK_DEMO_BUILD === '1' ? { 'process.env.ARBUZIK_DEMO': '"1"' } : {}),
  },
  logLevel: 'info',
};

await build({ ...common, entryPoints: ['src/main/main.ts'], outfile: 'dist/main/main.js' });
await build({ ...common, entryPoints: ['src/preload/preload.ts'], outfile: 'dist/preload/preload.js', external: ['electron'] });
