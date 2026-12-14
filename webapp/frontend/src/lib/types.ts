/* Shared domain types. Screens import only the slices they need. */

export type Screen = 'overview' | 'download' | 'log' | 'settings';
export type ThemeChoice = 'system' | 'light' | 'dark';
export type ResolvedTheme = 'light' | 'dark';
export type Lang = 'en' | 'vi';
export type LogKind = 'info' | 'ok' | 'warn';
export type StatusKind = 'ok' | 'work' | 'warn';
export type BusyKind = 'info' | 'download' | null;
export type LegalKind = 'terms' | 'privacy' | 'cookies';
export type FmtTabName = 'video' | 'audio' | 'other';

export interface Settings {
  theme: ThemeChoice;
  language: Lang;
  boot: boolean;
  defaultFormat: string;
  autoScroll: boolean;
  clearBefore: boolean;
}

export interface LogEntry {
  time: string;
  kind: LogKind;
  text: string;
}

export type FmtRow = { key: string; label: string; spec: string };
