import type { LogKind, Screen } from './types';

export const TITLES: Record<Screen, string> = {
  overview: 'overviewTitle',
  download: 'downloadTitle',
  log: 'logTitle',
  settings: 'settingsTitle',
};
export const KIND_LABEL: Record<LogKind, string> = { info: 'INFO', ok: 'OK', warn: 'WARN' };

