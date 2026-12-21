import { Suspense, lazy, useCallback, useEffect, useState } from 'react';
import type { Account, AppInfo, PlayState, Profile as ProfileData, Settings as S, UpdateState } from '../shared/ipc';
import { bridge } from './lib/bridge';
import { I18nProvider } from './lib/i18n';
import { useApi } from './lib/useApi';
import { Background } from './components/Background';
import { Sidebar, type Tab } from './components/Sidebar';
import { TitleBar } from './components/TitleBar';
import { ToastProvider } from './components/Toast';
import { AuthModal } from './pages/AuthModal';
import { Community } from './pages/Community';
import { Features } from './pages/Features';
import { Home } from './pages/Home';
import { NewsPage } from './pages/NewsPage';
import { Settings } from './pages/Settings';
import { Admin } from './pages/Admin';
import { setReducedMotion } from './lib/site3d';

// Профиль — отдельным чанком (3D-персонаж подгружает three.js только при открытии).
const Profile = lazy(() => import('./pages/Profile').then((m) => ({ default: m.Profile })));

export function App({ info, initialSettings }: { info: AppInfo; initialSettings: S }) {
  const [tab, setTab] = useState<Tab>('home');
  const [settings, setSettings] = useState<S>(initialSettings);
  const [account, setAccount] = useState<Account | null>(null);
  const [authOpen, setAuthOpen] = useState(false);
  const [play, setPlay] = useState<PlayState>({ phase: 'idle' });
  const [update, setUpdate] = useState<UpdateState>({ status: 'idle' });
  const [afterLogin, setAfterLogin] = useState<(() => void) | null>(null);
  // Витрина фишек (WebGL) создаётся один раз и дальше просто прячется — сцены не пересобираются.
  const [featuresSeen, setFeaturesSeen] = useState(false);
  useEffect(() => {
    if (tab === 'features') setFeaturesSeen(true);
  }, [tab]);
  // Админ вышел из аккаунта — вкладка админки закрывается.
  useEffect(() => {
    if (tab === 'admin' && !account?.admin) setTab('home');
  }, [tab, account]);

  // Профиль живёт здесь, а не на своей вкладке: ранг и лицо со скина видны и в боковой панели.
  const profile = useApi<ProfileData | null>(async () => (account ? bridge().data.profile() : { ok: true, data: null }), [account?.name], 30_000);
  const { reload } = profile;
  useEffect(() => {
    if (tab === 'profile') void reload();
  }, [tab, reload]);
  // После смены аккаунта на миг остаются данные прежнего — их не показываем.
  const mine = profile.data?.name.toLowerCase() === account?.name.toLowerCase() ? profile.data : null;

  useEffect(() => {
    const offGame = bridge().game.onState(setPlay);
    const offUpd = bridge().updater.onState(setUpdate);
    void bridge().updater.state().then(setUpdate);
    void bridge().auth.current().then(setAccount);
    // При старте — тихая проверка файлов: кнопка покажет «Играть» или «Обновить».
    void bridge().game.state().then((s) => (s.phase === 'idle' ? bridge().game.check() : s)).then(setPlay);
    return () => {
      offGame();
      offUpd();
    };
  }, []);

  useEffect(() => {
    document.documentElement.lang = settings.lang;
  }, [settings.lang]);

  // Анимации — своя настройка лаунчера. Раньше лаунчер слушался «эффектов анимации» Windows,
  // и если они выключены, замирало всё: видео-фон, наведение, скин. Теперь решает только игрок.
  useEffect(() => {
    document.documentElement.classList.toggle('reduce-motion', !settings.motion);
    setReducedMotion(!settings.motion);
  }, [settings.motion]);

  const changeSettings = useCallback(async (p: Partial<S>) => {
    setSettings((s) => ({ ...s, ...p }));
    setSettings(await bridge().settings.set(p));
  }, []);

  const requireLogin = (then: () => void) => {
    if (account) return then();
    setAfterLogin(() => then);
    setAuthOpen(true);
  };

  const onPlay = () => requireLogin(() => void bridge().game.play().then(setPlay));
  const onTab = (t: Tab) => (t === 'profile' ? requireLogin(() => setTab('profile')) : setTab(t));

  return (
    <I18nProvider lang={settings.lang}>
      <ToastProvider>
        <Background animated={settings.animatedBackground} paused={play.phase === 'running'} deep={tab !== 'home'} />
        <div className="app">
          <TitleBar instance={info.instance} />
          <div className="app__body">
            <Sidebar tab={tab} onTab={onTab} account={account} profile={mine} onLogin={() => setAuthOpen(true)} update={update} />
            <main className="content">
              {featuresSeen && <Features active={tab === 'features'} />}
              <div className="content__page" key={tab}>
              {tab === 'home' && <Home account={account} play={play} onPlay={onPlay} onAllNews={() => setTab('news')} />}
              {tab === 'news' && <NewsPage />}
              {tab === 'profile' && account && (
                <Suspense fallback={null}>
                <Profile
                  account={account}
                  profile={{ ...profile, data: mine }}
                  onLoggedOut={() => {
                    setAccount(null);
                    setTab('home');
                  }}
                />
                </Suspense>
              )}
              {tab === 'community' && <Community />}
              {tab === 'settings' && <Settings settings={settings} onChange={changeSettings} info={info} play={play} onRepair={() => requireLogin(() => void bridge().game.repair().then(setPlay))} />}
              {tab === 'admin' && account?.admin && <Admin settings={settings} onChange={changeSettings} />}
              </div>
            </main>
          </div>
        </div>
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
