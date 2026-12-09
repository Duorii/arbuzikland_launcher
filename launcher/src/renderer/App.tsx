import { Suspense, lazy, useCallback, useEffect, useState } from 'react';
import type { Account, AppInfo, MsState, PlayState, Settings as S, UpdateState } from '../shared/ipc';
import { CONFIG } from '../shared/config';
import { bridge } from './lib/bridge';
import { I18nProvider } from './lib/i18n';
import { Background } from './components/Background';
import { Sidebar, type Tab } from './components/Sidebar';
import { TitleBar } from './components/TitleBar';
import { ToastProvider } from './components/Toast';
import { AuthModal } from './pages/AuthModal';
import { MicrosoftModal } from './components/MicrosoftModal';
import { Community } from './pages/Community';
import { Features } from './pages/Features';
import { Home } from './pages/Home';
import { NewsPage } from './pages/NewsPage';
import { Settings } from './pages/Settings';

// skinview3d тяжёлый — грузим профиль отдельным чанком.
const Profile = lazy(() => import('./pages/Profile').then((m) => ({ default: m.Profile })));

export function App({ info, initialSettings }: { info: AppInfo; initialSettings: S }) {
  const [tab, setTab] = useState<Tab>('home');
  const [settings, setSettings] = useState<S>(initialSettings);
  const [account, setAccount] = useState<Account | null>(null);
  const [authOpen, setAuthOpen] = useState(false);
  const [play, setPlay] = useState<PlayState>({ phase: 'idle' });
  const [update, setUpdate] = useState<UpdateState>({ status: 'idle' });
  const [afterLogin, setAfterLogin] = useState<(() => void) | null>(null);
  const [ms, setMs] = useState<MsState>({ status: 'none' });
  const [msOpen, setMsOpen] = useState(false);
  const [afterMs, setAfterMs] = useState<(() => void) | null>(null);

  useEffect(() => {
    const offGame = bridge().game.onState(setPlay);
    const offUpd = bridge().updater.onState(setUpdate);
    const offMs = bridge().ms.onState(setMs);
    void bridge().ms.state().then(setMs);
    void bridge().updater.state().then(setUpdate);
    void bridge().auth.current().then(setAccount);
    // При старте — тихая проверка файлов: кнопка покажет «Играть» или «Обновить».
    void bridge().game.state().then((s) => (s.phase === 'idle' ? bridge().game.check() : s)).then(setPlay);
    return () => {
      offGame();
      offUpd();
      offMs();
    };
  }, []);

  useEffect(() => {
    document.documentElement.lang = settings.lang;
  }, [settings.lang]);

  const changeSettings = useCallback(async (p: Partial<S>) => {
    setSettings((s) => ({ ...s, ...p }));
    setSettings(await bridge().settings.set(p));
  }, []);

  const requireLogin = (then: () => void) => {
    if (account) return then();
    setAfterLogin(() => then);
    setAuthOpen(true);
  };

  /** Режим vanilla: перед запуском нужен Microsoft-аккаунт с купленным Minecraft. */
  const needsMs = CONFIG.gameMode === 'vanilla';
  const requireMs = (then: () => void) => {
    if (!needsMs || ms.status === 'linked') return then();
    setAfterMs(() => then);
    setMsOpen(true);
  };
  const openMs = () => {
    setAfterMs(null);
    setMsOpen(true);
  };

  const onPlay = () => requireLogin(() => requireMs(() => void bridge().game.play().then(setPlay)));
  const onTab = (t: Tab) => (t === 'profile' ? requireLogin(() => setTab('profile')) : setTab(t));

  return (
    <I18nProvider lang={settings.lang}>
      <ToastProvider>
        <Background animated={settings.animatedBackground} paused={play.phase === 'running'} deep={tab !== 'home'} />
        <div className="app">
          <TitleBar demo={info.demoMode} />
          <div className="app__body">
            <Sidebar tab={tab} onTab={onTab} account={account} onLogin={() => setAuthOpen(true)} update={update} />
            <main className="content" key={tab}>
              {tab === 'home' && (
                <Home
                  account={account}
                  play={play}
                  onPlay={onPlay}
                  onAllNews={() => setTab('news')}
                  ms={needsMs ? ms : null}
                  onMs={openMs}
                  onMsLogout={() => void bridge().ms.logout().then(setMs)}
                />
              )}
              {tab === 'news' && <NewsPage />}
              {tab === 'features' && <Features />}
              {tab === 'profile' && account && (
                <Suspense fallback={null}>
                <Profile
                  account={account}
                  ms={needsMs ? ms : null}
                  onMs={openMs}
                  onMsLogout={() => void bridge().ms.logout().then(setMs)}
                  onLoggedOut={() => {
                    setAccount(null);
                    setTab('home');
                  }}
                />
                </Suspense>
              )}
              {tab === 'community' && <Community />}
              {tab === 'settings' && <Settings settings={settings} onChange={changeSettings} info={info} play={play} onRepair={() => requireLogin(() => requireMs(() => void bridge().game.repair().then(setPlay)))} />}
            </main>
          </div>
        </div>
        {msOpen && (
          <MicrosoftModal
            state={ms}
            onClose={() => {
              setMsOpen(false);
              setAfterMs(null);
            }}
            onLinked={() => {
              setMsOpen(false);
              afterMs?.();
              setAfterMs(null);
            }}
          />
        )}
        {authOpen && (
          <AuthModal
            onClose={() => {
              setAuthOpen(false);
              setAfterLogin(null);
            }}
            onDone={(a) => {
              setAccount(a);
              setAuthOpen(false);
              afterLogin?.();
              setAfterLogin(null);
            }}
          />
        )}
      </ToastProvider>
    </I18nProvider>
  );
}
