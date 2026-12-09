// Сборка установщика Windows через NSIS напрямую — работает на Linux без Wine.
//   node scripts/build-installer.mjs          → полная версия
//   node scripts/build-installer.mjs --demo   → демо (примерные данные, без автообновления)
// Нужен makensis (Ubuntu/Debian: sudo apt install nsis).
// Результат: release/ArbuzikLandClient[-Demo]-Setup-<версия>.exe
//
// Для автообновления полной версии всё равно используйте `npm run dist:win` на Windows
// или GitHub Actions: только electron-builder создаёт latest.yml и подписывает файлы.
import { execSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';

const demo = process.argv.includes('--demo');
const env = { ...process.env, ...(demo ? { ARBUZIK_DEMO_BUILD: '1', ARBUZIK_DEMO: '1' } : {}) };
const run = (cmd) => execSync(cmd, { stdio: 'inherit', env });

const pkg = JSON.parse(fs.readFileSync('package.json', 'utf8'));
const version = pkg.version;
const config = demo ? 'electron-builder.demo.yml' : 'electron-builder.yml';
const out = path.resolve('release', `ArbuzikLandClient${demo ? '-Demo' : ''}-Setup-${version}.exe`);

run('npx tsc -p tsconfig.json --noEmit');
run('node scripts/build-main.mjs');
run('npx vite build');
fs.rmSync('release/win-unpacked', { recursive: true, force: true });
run(`npx electron-builder --win dir -c ${config} --publish never`);

// Иконка .ico из build/icon.png (electron-builder кладёт её в release/.icon-ico).
const ico = path.resolve('release/.icon-ico/icon.ico');
if (!fs.existsSync(ico)) throw new Error('Не найден release/.icon-ico/icon.ico — проверьте build/icon.png');

// NSIS правильно показывает UTF-8 текст лицензии только с BOM.
function licenseWithBom() {
  const src = fs.readFileSync('build/license_ru.txt', 'utf8').replace(/^\uFEFF/, '');
  const dst = path.resolve('release/license_ru.bom.txt');
  fs.writeFileSync(dst, '\uFEFF' + src, 'utf8');
  return dst;
}

const defs = {
  APP_VERSION: version,
  APP_DIR: path.resolve('release/win-unpacked'),
  OUT_FILE: out,
  ICON: ico,
  LICENSE: licenseWithBom(),
};
const args = Object.entries(defs).map(([k, v]) => `"-D${k}=${v}"`).join(' ');
run(`makensis -V2 ${args} build/installer.nsi`);
console.log(`\nГотово: ${out}`);
