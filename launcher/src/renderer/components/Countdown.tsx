import { useEffect, useState } from 'react';
import { useI18n } from '../lib/i18n';

export function useCountdown(iso: string | undefined): string {
  const { t } = useI18n();
  const [now, setNow] = useState(Date.now());
  useEffect(() => {
    const id = window.setInterval(() => setNow(Date.now()), 30_000);
    return () => window.clearInterval(id);
  }, []);
  if (!iso) return '—';
  const ms = Math.max(0, new Date(iso).getTime() - now);
  const d = Math.floor(ms / 86400000);
  const h = Math.floor((ms % 86400000) / 3600000);
  const m = Math.floor((ms % 3600000) / 60000);
  return d > 0 ? `${d}${t('time.d')} ${h}${t('time.h')}` : `${h}${t('time.h')} ${m}${t('time.m')}`;
}
