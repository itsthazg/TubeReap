import { Icon, I } from './Icon';
import type { Strings } from '../lib/strings';
import type { ResolvedTheme, Screen, ThemeChoice } from '../lib/types';

export function TopBar({
  t,
  resolvedTheme,
  setThemeChoice,
  setScreen,
}: {
  t: Strings;
  resolvedTheme: ResolvedTheme;
  setThemeChoice: (choice: ThemeChoice) => void;
  setScreen: (screen: Screen) => void;
}) {
  return (
<header className="topbar">
        <button
          type="button"
          className="brand"
          onClick={() => setScreen('overview')}
          aria-label={t.brandAria}
        >
          <span className="brand-mark">
            <img src="/favicon.png" alt="" />
          </span>
          <span className="brand-text">
            <strong>TubeReap</strong>
            <small>Media downloader</small>
          </span>
        </button>
        <div className="theme-pill" role="group" aria-label={t.themeGroup}>
          <button
            type="button"
            className="theme-btn"
            aria-label={t.lightAria}
            aria-pressed={resolvedTheme === 'light'}
            onClick={() => setThemeChoice('light')}
          >
            <Icon>{I.sun}</Icon>
          </button>
          <button
            type="button"
            className="theme-btn"
            aria-label={t.darkAria}
            aria-pressed={resolvedTheme === 'dark'}
            onClick={() => setThemeChoice('dark')}
          >
            <Icon>{I.moon}</Icon>
          </button>
        </div>
      </header>
  );
}
