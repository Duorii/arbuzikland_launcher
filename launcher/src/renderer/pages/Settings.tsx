import { useEffect, useState } from 'react';
import type { AppInfo, PlayState, Settings as S, UpdateState } from '../../shared/ipc';
import { CONFIG } from '../../shared/config';
import { bridge } from '../lib/bridge';
import { useI18n } from '../lib/i18n';
import { Modal } from '../components/Modal';
import { IconChip, IconDoc, IconFolder, IconGlobe, IconMonitor, IconRefresh, IconSparkle } from '../components/Icons';

const RESOLUTIONS = [
  [1280, 720],
  [1366, 768],
  [1600, 900],
  [1920, 1080],
  [2560, 1440],
];

function Toggle({ on, onChange, label }: { on: boolean; onChange: (v: boolean) => void; label: string }) {
  return <button className="toggle" role="switch" aria-checked={on} aria-label={label} onClick={() => onChange(!on)} />;
}

export function Settings({ settings, onChange, info, play, onRepair }: { settings: S; onChange: (p: Partial<S>) => void; info: AppInfo; play: PlayState; onRepair: () => void }) {
  const { t } = useI18n();
  const [ram, setRam] = useState(settings.memoryMb);
  const [logs, setLogs] = useState<string | null>(null);
  useEffect(() => setRam(settings.memoryMb), [settings.memoryMb]);
  const [upd, setUpd] = useState<UpdateState>({ status: 'idle' });
  useEffect(() => {
    void bridge().updater.state().then(setUpd);
    return bridge().updater.onState(setUpd);
  }, []);
  const updText =
    upd.status === 'checking'
      ? 'Проверяю обновления…'
      : upd.status === 'latest'
        ? `У вас последняя версия ✓ (проверено в ${new Date(upd.checkedAt).toLocaleTimeString('ru-RU', { hour: '2-digit', minute: '2-digit' })})`
        : upd.status === 'downloading'
          ? `Скачивается версия ${upd.version}: ${upd.percent}%`
          : upd.status === 'ready'
            ? `Версия ${upd.version} скачана — нажмите «Перезапустить» слева`
            : upd.status === 'error'
              ? 'Не получилось проверить обновления (нет интернета?)'
              : 'Обновления проверяются при каждом запуске';

  const total = info.totalMemoryMb;
  const min = 2048;
  const max = Math.max(min + 1024, Math.min(16384, total - 2048));
  const rec = Math.max(3072, Math.min(6144, Math.floor(total / 2 / 512) * 512));
  const pos = (v: number) => ((v - min) / (max - min)) * 100;
  const gb = (mb: number) => (mb / 1024).toFixed(mb % 1024 ? 1 : 0);
  const busy = ['checking', 'downloading', 'launching', 'running'].includes(play.phase);

  return (
    <div className="page">
      <div className="page-head">
        <h1>{t('settings.title')}</h1>
      </div>
      <div className="settings">
        <section className="glass card">
          <div className="card__title">
            <IconChip />
            {t('settings.game')}
          </div>
          <div className="ram">
            <div className="row row--between">
              <span className="setting__label">{t('settings.ram')}</span>
              <span className="ram__value">{gb(ram)} ГБ</span>
            </div>
            <input
              className="range"
              type="range"
              min={min}
              max={max}
              step={512}
              value={ram}
              style={{ ['--p' as string]: `${pos(ram)}%` }}
              onChange={(e) => setRam(Number(e.target.value))}
              onPointerUp={() => onChange({ memoryMb: ram })}
              onKeyUp={() => onChange({ memoryMb: ram })}
              aria-label={t('settings.ram')}
            />
            <div className="ram__scale">
              <span>{gb(min)} ГБ</span>
              <span className="ram__rec" style={{ left: `${pos(rec)}%` }}>
                ▲ {t('settings.ram.rec', { v: `${gb(rec)} ГБ` })}
              </span>
              <span style={{ position: 'absolute', right: 0 }}>{t('settings.ram.of', { v: gb(total) })}</span>
            </div>
          </div>

          <div className="setting" style={{ marginTop: 10 }}>
            <div>
              <div className="setting__label">{t('settings.resolution')}</div>
            </div>
            <select
              className="select"
              value={`${settings.width}x${settings.height}`}
              onChange={(e) => {
                const [w, h] = e.target.value.split('x').map(Number);
                onChange({ width: w, height: h });
              }}
            >
              {RESOLUTIONS.map(([w, h]) => (
                <option key={w} value={`${w}x${h}`}>
                  {w} × {h}
                </option>
              ))}
              {!RESOLUTIONS.some(([w, h]) => w === settings.width && h === settings.height) && (
                <option value={`${settings.width}x${settings.height}`}>
                  {settings.width} × {settings.height}
                </option>
              )}
            </select>
          </div>
          <div className="setting">
            <div className="setting__label">{t('settings.fullscreen')}</div>
            <Toggle label={t('settings.fullscreen')} on={settings.fullscreen} onChange={(v) => onChange({ fullscreen: v })} />
          </div>
          <div className="setting">
            <div className="setting__label">{t('settings.closeOnLaunch')}</div>
            <Toggle label={t('settings.closeOnLaunch')} on={settings.closeOnLaunch} onChange={(v) => onChange({ closeOnLaunch: v })} />
          </div>
          <div className="setting">
            <div className="setting__label">{t('settings.closeToTray')}</div>
            <Toggle label={t('settings.closeToTray')} on={settings.closeToTray} onChange={(v) => onChange({ closeToTray: v })} />
          </div>
        </section>

        <section className="glass card">
          <div className="card__title">
            <IconFolder />
            {t('settings.folders')}
          </div>
          <p className="muted small" style={{ marginTop: 0 }}>
            {t('settings.folders.desc')}
          </p>
          <div className="row row--wrap">
            <button className="btn" onClick={() => bridge().game.openFolder('resourcepacks')}>
              <IconFolder />
              {t('settings.resourcepacks')}
            </button>
            <button className="btn" onClick={() => bridge().game.openFolder('shaderpacks')}>
              <IconSparkle />
              {t('settings.shaderpacks')}
            </button>
            <button className="btn" onClick={() => bridge().game.openFolder('screenshots')}>
              <IconMonitor />
              {t('settings.screenshots')}
            </button>
          </div>

          <div className="card__title" style={{ marginTop: 22 }}>
            <IconRefresh />
            {t('settings.repair')}
          </div>
          <p className="muted small" style={{ marginTop: 0 }}>
            {t('settings.repair.desc')}
          </p>
          <button className="btn btn--rind" disabled={busy} onClick={onRepair}>
            <IconRefresh />
            {t('settings.repair')}
          </button>
        </section>

        <section className="glass card">
          <div className="card__title">
            <IconGlobe />
            {t('settings.launcher')}
          </div>
          <div className="setting">
            <div>
              <div className="setting__label">{t('settings.animated')}</div>
              <div className="setting__desc">{t('settings.animated.desc')}</div>
            </div>
            <Toggle label={t('settings.animated')} on={settings.animatedBackground} onChange={(v) => onChange({ animatedBackground: v })} />
          </div>
          <div className="setting">
            <div>
              <div className="setting__label">{t('settings.motion')}</div>
              <div className="setting__desc">{t('settings.motion.desc')}</div>
            </div>
            <Toggle label={t('settings.motion')} on={settings.motion} onChange={(v) => onChange({ motion: v })} />
          </div>
          <div className="setting">
            <div className="setting__label">{t('settings.lang')}</div>
            <select className="select" value={settings.lang} onChange={(e) => onChange({ lang: e.target.value === 'en' ? 'en' : 'ru' })}>
              <option value="ru">Русский</option>
              <option value="en">English</option>
            </select>
          </div>
        </section>

        <section className="glass card">
          <div className="card__title">
            <IconDoc />
            {t('settings.logs')}
          </div>
          <div className="row row--wrap">
            <button className="btn" onClick={async () => setLogs(await bridge().game.readLog())}>
              <IconDoc />
              {t('settings.logs.open')}
            </button>
            <button className="btn" onClick={() => bridge().game.openFolder('logs')}>
              <IconFolder />
              {t('settings.logs.folder')}
            </button>
          </div>
          <div className="row row--wrap" style={{ alignItems: 'center', marginTop: 12 }}>
            <button className="btn btn--sm" disabled={upd.status === 'checking' || upd.status === 'downloading'} onClick={() => bridge().updater.check()}>
              <IconRefresh />
              Проверить обновления
            </button>
            <span className="small" role="status" aria-live="polite">
              {updText}
            </span>
          </div>
          <p className="muted small" style={{ marginBottom: 0 }}>
            {t('settings.about')}: {CONFIG.clientName} · {t('settings.version', { v: info.version })} · {info.platform}-{info.arch}
            {info.demoMode && <> · {t('settings.demo')}</>}
            <br />
            <span className="selectable">{info.gameDir}</span>
          </p>
        </section>
      </div>
      {logs !== null && (
        <Modal size="wide" onClose={() => setLogs(null)}>
          <h2 style={{ fontSize: 20, marginBottom: 14 }}>{t('settings.logs')}</h2>
          <pre className="logs">{logs}</pre>
        </Modal>
      )}
    </div>
  );
}
