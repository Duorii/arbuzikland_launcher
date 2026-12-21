import { apiFetch } from './http';
import type { Backend, GameSession, LoginResponse } from './backend';
import type { ChangelogEntry, NewsItem, Profile, ServerStatus, SessionInfo, WipeInfo } from '../../shared/ipc';

type Ok<T> = { ok: true } & T;

export const realBackend: Backend = {
  nickFree: async (name) => (await apiFetch<Ok<{ available: boolean }>>(`/auth/nick/${encodeURIComponent(name)}`)).available,
  login: (name, password, device) =>
    apiFetch<Ok<LoginResponse>>('/auth/login', { method: 'POST', body: { name, password, device, client: 'launcher' } }),
  register: (name, password, email, device) =>
    apiFetch<Ok<LoginResponse>>('/auth/register', {
      method: 'POST',
      body: { name, password, email, device, client: 'launcher' },
    }),
  licenceChallenge: async () => (await apiFetch<Ok<{ serverId: string }>>('/auth/licence/challenge', { method: 'POST', body: {} })).serverId,
  licenceLogin: (serverId, name, device) =>
    apiFetch<Ok<LoginResponse>>('/auth/licence/login', { method: 'POST', body: { serverId, name, device } }),
  linkLicence: async (token, serverId, name) => {
    await apiFetch('/auth/licence/link', { method: 'POST', token, body: { serverId, name } });
  },
  unlinkLicence: async (token) => {
    await apiFetch('/auth/licence', { method: 'DELETE', token });
  },
  refresh: (refreshToken) => apiFetch<Ok<LoginResponse>>('/auth/refresh', { method: 'POST', body: { refreshToken } }),
  logout: async (refreshToken) => {
    await apiFetch('/auth/logout', { method: 'POST', body: { refreshToken } });
  },
  logoutAll: async (token) => {
    await apiFetch('/auth/logout-all', { method: 'POST', token, body: {} });
  },
  sessions: async (token) => (await apiFetch<Ok<{ sessions: SessionInfo[] }>>('/auth/sessions', { token })).sessions,
  revokeSession: async (token, id) => {
    await apiFetch(`/auth/sessions/${encodeURIComponent(id)}`, { method: 'DELETE', token });
  },
  changePassword: async (token, oldPassword, newPassword) => {
    await apiFetch('/auth/password', { method: 'POST', token, body: { oldPassword, newPassword } });
  },

  status: async () => (await apiFetch<Ok<{ status: ServerStatus }>>('/server/status')).status,
  news: async () => (await apiFetch<Ok<{ items: NewsItem[] }>>('/news?limit=50')).items,
  wipe: async (token) => (await apiFetch<Ok<{ wipe: WipeInfo }>>('/wipe', { token })).wipe,
  voteWipe: async (token, option) =>
    (await apiFetch<Ok<{ wipe: WipeInfo }>>('/wipe/vote', { method: 'POST', token, body: { option } })).wipe,
  profile: async (token) => (await apiFetch<Ok<{ profile: Profile }>>('/profile/me', { token })).profile,
  redeemPromo: async (token, code) =>
    (await apiFetch<Ok<{ message: string }>>('/promo/redeem', { method: 'POST', token, body: { code } })).message,
  changelog: async () => (await apiFetch<Ok<{ entries: ChangelogEntry[] }>>('/launcher/changelog')).entries,
  gameSession: (token, licensed) =>
    apiFetch<Ok<GameSession>>('/launcher/game-session', { method: 'POST', token, body: { licensed } }),

  adminNews: async (token, n) => {
    await apiFetch('/admin/news', { method: 'POST', token, body: n });
  },
  adminWipe: async (token, w) => {
    await apiFetch('/admin/wipe', { method: 'POST', token, body: w });
  },
  adminPromo: async (token, p) => {
    await apiFetch('/admin/promo', { method: 'POST', token, body: p });
  },
};
