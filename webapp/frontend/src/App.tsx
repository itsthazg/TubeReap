import { useEffect, useState } from 'react';
import { useReducedMotion } from 'motion/react';
import { Tabs } from '@animate-ui/react/primitives/radix-ui';
import { downloadUrl, fetchInfo, hostOf, probeDownload, validateUrl, type InfoDto } from './api';
import { Dock } from './components/Dock';
import { Footer } from './components/Footer';
import { BootScreen, CookieBanner, ForcedDarkBanner, LegalDialog } from './components/Overlays';
import { TopBar } from './components/TopBar';
import { useServerHealth } from './hooks/useServerHealth';
import { TITLES } from './lib/constants';
import { initialTabFor } from './lib/formats';
import { nowTime } from './lib/log';
import { COUNTS_KEY, DEFAULT_SETTINGS, loadJson, loadSettings, saveJson, SETTINGS_KEY } from './lib/settings';
import { STR, type Strings } from './lib/strings';
import { applyThemeToDom, resolveTheme } from './lib/theme';
import type { LogEntry, LogKind, Screen, Settings, StatusKind, ThemeChoice } from './lib/types';
import { DownloadScreen } from './screens/DownloadScreen';
import { LogScreen } from './screens/LogScreen';
import { OverviewScreen } from './screens/OverviewScreen';
import { SettingsScreen } from './screens/SettingsScreen';

/**
 * Application composition root (SOLID): App owns state and hands each
 * screen only the props it needs (Interface Segregation); pure logic
 * lives in lib/, the server calls in api.ts, and each screen renders
 * itself. Screens receive callbacks, never concrete services
 * (Dependency Inversion).
 */

export default function App() {
  const reduceMotion = useReducedMotion() ?? false;
  const [screen, setScreen] = useState<Screen>('overview');
  const [settings, setSettings] = useState<Settings>(loadSettings);
  const t: Strings = STR[settings.language];
  const locale = settings.language === 'vi' ? 'vi-VN' : 'en-US';
  const [counts, setCounts] = useState(() => loadJson(COUNTS_KEY, { sent: 0, errors: 0 }));
  const [logEntries, setLogEntries] = useState<LogEntry[]>(() => [
    { time: nowTime(), kind: 'ok', text: STR[settings.language].logReady },
    { time: nowTime(), kind: 'info', text: STR[settings.language].logWaiting },
  ]);

  const [url, setUrl] = useState('');
  const [format, setFormat] = useState(settings.defaultFormat);
  const [urlError, setUrlError] = useState<string | null>(null);
  const [info, setInfo] = useState<InfoDto | null>(null);
  const [downloadingFormat, setDownloadingFormat] = useState<string | null>(null);
  const [justDone, setJustDone] = useState(false);
  const [legalOpen, setLegalOpen] = useState<null | 'terms' | 'privacy' | 'cookies'>(null);
  const [cookieConsent, setCookieConsent] = useState<boolean>(() => {
    try {
      return !!window.localStorage.getItem('tubereap-cookie-consent');
    } catch {
      return false;
    }
  });
  const [fmtTab, setFmtTab] = useState<'video' | 'audio' | 'other'>('video');
  const [busy, setBusy] = useState<'info' | 'download' | null>(null);
  const [progressText, setProgressText] = useState('');
  const [status, setStatus] = useState<{ kind: StatusKind; text: string }>({
    kind: 'ok',
    text: STR[settings.language].statusReady,
  });
  const [originalUrl, setOriginalUrl] = useState<string | null>(null);
  const [copyFeedback, setCopyFeedback] = useState('');
  const [bootVisible, setBootVisible] = useState(
    () => settings.boot && !window.matchMedia('(prefers-reduced-motion: reduce)').matches,
  );
  // Samsung Internet va Coc Coc mac dinh ep toi trang bang thuat toan rieng,
  // ke ca khi da khai bao color-scheme/prefers-color-scheme. Hien huong dan tat no.
  const [forcedDarkBrowser, setForcedDarkBrowser] = useState<'samsung' | 'coccoc' | null>(() => {
    const ua = navigator.userAgent;
    const browser = /SamsungBrowser/i.test(ua)
      ? 'samsung'
      : /CocBrowser|CocCoc/i.test(ua)
        ? 'coccoc'
        : null;
    if (!browser) return null;
    try {
      if (window.localStorage.getItem('tubereap-forcedark-banner-off') === browser) return null;
      if (browser === 'samsung' && window.localStorage.getItem('tubereap-samsung-banner-off')) {
        return null;
      }
    } catch {
      /* van hien banner */
    }
    return browser;
  });

  /* ----- chu de ----- */
  const resolvedTheme = resolveTheme(settings.theme);

  useEffect(() => {
    applyThemeToDom(resolvedTheme);
  }, [resolvedTheme]);

  useEffect(() => {
    const mq = window.matchMedia('(prefers-color-scheme: dark)');
    const onChange = () => {
      if (settings.theme === 'system') applyThemeToDom(mq.matches ? 'dark' : 'light');
    };
    if (typeof mq.addEventListener === 'function') {
      mq.addEventListener('change', onChange);
      return () => mq.removeEventListener('change', onChange);
    }
    mq.addListener(onChange); // Safari/WebKit cu
    return () => mq.removeListener(onChange);
  }, [settings.theme]);

  useEffect(() => {
    document.documentElement.lang = settings.language;
  }, [settings.language]);

  const updateSettings = (patch: Partial<Settings>) => {
    setSettings((prev) => {
      const next = { ...prev, ...patch };
      saveJson(SETTINGS_KEY, next);
      return next;
    });
  };

  /** Chon theme: ap len DOM ngay trong su kien bam roi moi luu state. */
  const setThemeChoice = (choice: ThemeChoice) => {
    applyThemeToDom(resolveTheme(choice));
    updateSettings({ theme: choice });
  };

  /* ----- man hinh khoi dong ----- */
  useEffect(() => {
    if (!bootVisible) return;
    const t = window.setTimeout(() => setBootVisible(false), 1000);
    return () => window.clearTimeout(t);
  }, [bootVisible]);

  /* ----- chuyen man hinh: cuon len dau + focus tieu de ----- */
  useEffect(() => {
    window.scrollTo({ top: 0, behavior: reduceMotion ? 'auto' : 'smooth' });
    document.getElementById(TITLES[screen])?.focus({ preventScroll: true });
  }, [screen, reduceMotion]);

  const serverVersion = useServerHealth(t.serverOffline);

  /* ----- nhat ky ----- */
  const log = (kind: LogKind, text: string) => {
    setLogEntries((prev) => [...prev, { time: nowTime(), kind, text }]);
  };

  const bumpCount = (key: 'sent' | 'errors') => {
    setCounts((prev) => {
      const next = { ...prev, [key]: prev[key] + 1 };
      saveJson(COUNTS_KEY, next);
      return next;
    });
  };

  /* ----- dan tu bo nho tam ----- */
  const pasteFromClipboard = async () => {
    if (!navigator.clipboard?.readText) {
      log('warn', t.msgClipboardFail);
      document.getElementById('urlInput')?.focus();
      return;
    }
    try {
      const text = await navigator.clipboard.readText();
      if (!text.trim()) {
        log('warn', t.msgClipboardEmpty);
        return;
      }
      setUrl(text.trim());
      setUrlError(null);
      log('info', t.msgPasted);
    } catch {
      log('warn', t.msgClipboardFail);
      document.getElementById('urlInput')?.focus();
    }
  };

  /* ----- lay thong tin ----- */
  const handleFetchInfo = async () => {
    if (busy) return;
    const trimmed = url.trim();
    const err = !trimmed ? t.urlRequired : validateUrl(trimmed) ? t.urlInvalid : null;
    setUrlError(err);
    if (err) {
      log('warn', err);
      return;
    }
    setJustDone(false);
    setBusy('info');
    setProgressText(t.converting);
    setStatus({ kind: 'work', text: t.statusWorking });
    log('info', `${t.msgConnectingPre}${hostOf(trimmed)}.`);
    try {
      const data = await fetchInfo(trimmed);
      setInfo(data);
      const selected =
        data.best ||
        (data.formats.length
          ? data.formats[data.formats.length - 1].format_id
          : settings.defaultFormat);
      setFormat(selected);
      setFmtTab(initialTabFor(data));
      setOriginalUrl(null);
      setStatus({ kind: 'ok', text: t.statusReady });
      log('ok', `${t.msgFoundPre}${data.formats.length}${t.msgFoundMid}"${data.title || data.id}".`);
    } catch (e) {
      setStatus({ kind: 'warn', text: t.statusWarn });
      log('warn', `${t.msgInfoFailPrefix}${(e as Error).message}`);
      setOriginalUrl(trimmed);
    } finally {
      setBusy(null);
    }
  };

  useEffect(() => {
    if (!justDone) return;
    const id = window.setTimeout(() => setJustDone(false), 6000);
    return () => window.clearTimeout(id);
  }, [justDone]);

  useEffect(() => {
    if (!legalOpen) return;
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setLegalOpen(null);
    };
    window.addEventListener('keydown', onKey);
    return () => {
      document.body.style.overflow = prevOverflow;
      window.removeEventListener('keydown', onKey);
    };
  }, [legalOpen]);

  /* ----- tai xuong ----- */
  const handleDownload = async (specOverride?: string) => {
    if (busy) return;
    const trimmed = url.trim();
    const err = !trimmed ? t.urlRequired : validateUrl(trimmed) ? t.urlInvalid : null;
    setUrlError(err);
    if (err) {
      log('warn', err);
      return;
    }
    const fmt = specOverride?.trim() || format.trim() || settings.defaultFormat || 'best';
    if (specOverride) setFormat(specOverride);
    setJustDone(false);
    if (settings.clearBefore) setLogEntries([]);
    setOriginalUrl(null);
    setDownloadingFormat(specOverride ?? null);
    setBusy('download');
    setProgressText(t.downloadingProcess);
    setStatus({ kind: 'work', text: t.statusWorking });
    log('info', `${t.msgConnectingPre}${hostOf(trimmed)}.`);
    try {
      await probeDownload(trimmed, fmt);
      const a = document.createElement('a');
      a.href = downloadUrl(trimmed, fmt);
      a.download = '';
      a.rel = 'noopener';
      document.body.appendChild(a);
      a.click();
      a.remove();
      bumpCount('sent');
      setStatus({ kind: 'ok', text: t.downloadDone });
      log('ok', t.msgSentOk);
      setProgressText(t.downloadDone);
      setJustDone(true);
    } catch (e) {
      bumpCount('errors');
      setStatus({ kind: 'warn', text: t.statusWarn });
      log('warn', t.msgDlFail);
      log('warn', (e as Error).message);
      setOriginalUrl(trimmed);
    } finally {
      setBusy(null);
      setDownloadingFormat(null);
    }
  };

  /* ----- sao chep dia chi server ----- */
  const copyOutput = async () => {
    const text = window.location.origin;
    let ok = false;
    try {
      await navigator.clipboard.writeText(text);
      ok = true;
    } catch {
      const area = document.createElement('textarea');
      area.value = text;
      area.setAttribute('readonly', '');
      area.style.position = 'fixed';
      area.style.opacity = '0';
      document.body.appendChild(area);
      area.select();
      try {
        ok = document.execCommand('copy');
      } catch {
        ok = false;
      }
      document.body.removeChild(area);
    }
    setCopyFeedback(ok ? t.copiedOk : t.copiedFail);
    window.setTimeout(() => setCopyFeedback(''), 2500);
  };

  const resetSettings = () => {
    applyThemeToDom(resolveTheme(DEFAULT_SETTINGS.theme));
    setSettings(DEFAULT_SETTINGS);
    saveJson(SETTINGS_KEY, DEFAULT_SETTINGS);
    setFormat(DEFAULT_SETTINGS.defaultFormat);
    log('info', t.msgResetDone);
  };

  const acceptCookies = () => {
    try {
      window.localStorage.setItem('tubereap-cookie-consent', '1');
      document.cookie = `tubereap-theme=${document.documentElement.dataset.theme || 'dark'}; max-age=31536000; path=/; SameSite=Lax`;
    } catch {
      /* bo qua */
    }
    setCookieConsent(true);
  };

  const handleDefaultFormat = (value: string) => {
    updateSettings({ defaultFormat: value });
    setFormat(value);
    log('info', `${t.msgDefFmtChangedPre}${value}.`);
  };

  const dismissForcedDark = () => {
    if (!forcedDarkBrowser) return;
    const browser = forcedDarkBrowser;
    setForcedDarkBrowser(null);
    try {
      window.localStorage.setItem('tubereap-forcedark-banner-off', browser);
    } catch {
      /* bo qua */
    }
  };

  const handleClearLog = () => {
    setLogEntries([]);
    log('info', t.logCleared);
  };

  return (
    <>
      <BootScreen visible={bootVisible} t={t} onDismiss={() => setBootVisible(false)} />

      <a className="skip-link" href="#main">
        {t.skip}
      </a>

      <TopBar t={t} resolvedTheme={resolvedTheme} setThemeChoice={setThemeChoice} setScreen={setScreen} />

      {forcedDarkBrowser && (
        <ForcedDarkBanner browser={forcedDarkBrowser} t={t} onClose={dismissForcedDark} />
      )}

      <Tabs.Root value={screen} onValueChange={(v) => setScreen(v as Screen)}>
        <main id="main" className="page">
          <OverviewScreen
            t={t}
            locale={locale}
            counts={counts}
            logEntries={logEntries}
            status={status}
            reduceMotion={reduceMotion}
            setScreen={setScreen}
          />
          <DownloadScreen
            t={t}
            url={url}
            setUrl={setUrl}
            urlError={urlError}
            setUrlError={setUrlError}
            pasteFromClipboard={pasteFromClipboard}
            handleFetchInfo={handleFetchInfo}
            busy={busy}
            info={info}
            fmtTab={fmtTab}
            setFmtTab={setFmtTab}
            downloadingFormat={downloadingFormat}
            handleDownload={handleDownload}
            progressText={progressText}
            justDone={justDone}
            status={status}
            setScreen={setScreen}
            setLegalOpen={setLegalOpen}
            reduceMotion={reduceMotion}
          />
          <LogScreen
            t={t}
            logEntries={logEntries}
            status={status}
            autoScroll={settings.autoScroll}
            originalUrl={originalUrl}
            copyFeedback={copyFeedback}
            onClearLog={handleClearLog}
            onCopyOutput={copyOutput}
          />
          <SettingsScreen
            t={t}
            settings={settings}
            resolvedTheme={resolvedTheme}
            reduceMotion={reduceMotion}
            setThemeChoice={setThemeChoice}
            updateSettings={updateSettings}
            onDefaultFormatChange={handleDefaultFormat}
            resetSettings={resetSettings}
          />
          <Footer t={t} serverVersion={serverVersion} setLegalOpen={setLegalOpen} />
        </main>

        <Dock t={t} />
      </Tabs.Root>

      <CookieBanner
        accepted={cookieConsent}
        t={t}
        reduceMotion={reduceMotion}
        onAcceptCookies={acceptCookies}
        onLearnCookies={() => setLegalOpen('cookies')}
      />

      <LegalDialog kind={legalOpen} t={t} reduceMotion={reduceMotion} onClose={() => setLegalOpen(null)} />
    </>
  );
}
