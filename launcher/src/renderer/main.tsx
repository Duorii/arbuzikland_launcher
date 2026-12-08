import { createRoot } from 'react-dom/client';
import '@fontsource/unbounded/500.css';
import '@fontsource/unbounded/600.css';
import '@fontsource/unbounded/700.css';
import '@fontsource/unbounded/800.css';
import '@fontsource/nunito/400.css';
import '@fontsource/nunito/600.css';
import '@fontsource/nunito/700.css';
import '@fontsource/nunito/800.css';
import './styles/app.css';
import { initBridge } from './lib/bridge';
import { App } from './App';

const api = await initBridge();
const [info, settings] = await Promise.all([api.app.info(), api.settings.get()]);
createRoot(document.getElementById('root')!).render(<App info={info} initialSettings={settings} />);
