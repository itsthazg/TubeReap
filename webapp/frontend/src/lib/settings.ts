import type { Settings } from './types';
import { cookieTheme } from './theme';

export const SETTINGS_KEY = 'tubereap-settings-v1';
export const COUNTS_KEY = 'tubereap-counts-v1';
export const DEFAULT_SETTINGS: Settings = {
  theme: 'system',
  language: 'en',
  boot: true,
  defaultFormat: 'best',
  autoScroll: true,
  clearBefore: false,
};
export function loadJson<T extends object>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(key);
    return raw ? { ...fallback, ...(JSON.parse(raw) as Partial<T>) } : { ...fallback };
  } catch {
    return { ...fallback };
  }
}

export function saveJson(key: string, value: unknown): void {
  try {
    localStorage.setItem(key, JSON.stringify(value));
  } catch {
    /* luu tru khong kha dung — bo qua */
  }
}

export function loadSettings(): Settings {
  const loaded = loadJson(SETTINGS_KEY, DEFAULT_SETTINGS);
  try {
    if (localStorage.getItem(SETTINGS_KEY) == null) {
      const fromCookie = cookieTheme();
      if (fromCookie) loaded.theme = fromCookie;
    }
  } catch {
    const fromCookie = cookieTheme();
    if (fromCookie) loaded.theme = fromCookie;
  }
  return loaded;
}

