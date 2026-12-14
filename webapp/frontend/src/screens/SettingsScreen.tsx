import { Tabs, Switch } from '@animate-ui/react/primitives/radix-ui';
import { Icon, I } from '../components/Icon';
import { PanelHead, SegmentedControl } from '../components/primitives';
import type { Strings } from '../lib/strings';
import type { Lang, ResolvedTheme, Settings, ThemeChoice } from '../lib/types';

export interface SettingsScreenProps {
  t: Strings;
  settings: Settings;
  resolvedTheme: ResolvedTheme;
  reduceMotion: boolean;
  setThemeChoice: (choice: ThemeChoice) => void;
  updateSettings: (patch: Partial<Settings>) => void;
  onDefaultFormatChange: (format: string) => void;
  resetSettings: () => void;
}

export function SettingsScreen({ t, settings, resolvedTheme, reduceMotion, setThemeChoice, updateSettings, onDefaultFormatChange, resetSettings }: SettingsScreenProps) {
  return (
<Tabs.Content value="settings" className="tab-panel">
            <div className="intro">
              <div>
                <h1 id="settingsTitle" tabIndex={-1}>
                  {t.setTitle}
                </h1>
                <p className="desc">
                  {t.setDesc}
                </p>
              </div>
            </div>

            <div className="stack">
              <div className="panel">
                <PanelHead
                  icon={resolvedTheme === 'dark' ? I.moon : I.sun}
                  title={t.ifaceTitle}
                  sub={t.ifaceSub}
                />
                <div className="setting-row">
                  <div>
                    <h3>{t.themeLabel}</h3>
                    <p>{t.themeDesc}</p>
                  </div>
                  <SegmentedControl
                    label={t.themeLabel}
                    options={[
                      ['system', t.themeSystem],
                      ['light', t.themeLight],
                      ['dark', t.themeDark],
                    ]}
                    value={settings.theme}
                    onChange={(value) => setThemeChoice(value as ThemeChoice)}
                    layoutId="theme-seg-pill"
                    reduceMotion={reduceMotion}
                  />
                </div>
                <div className="setting-row">
                  <div>
                    <h3>{t.langLabel}</h3>
                    <p>{t.langDesc}</p>
                  </div>
                  <SegmentedControl
                    label={t.langLabel}
                    options={[
                      ['en', 'English'],
                      ['vi', 'Tiếng Việt'],
                    ]}
                    value={settings.language}
                    onChange={(value) => updateSettings({ language: value as Lang })}
                    layoutId="lang-seg-pill"
                    reduceMotion={reduceMotion}
                  />
                </div>
                <div className="setting-row">
                  <div>
                    <h3>{t.bootLabel}</h3>
                    <p>{t.bootDesc}</p>
                  </div>
                  <Switch.Root
                    className="switch"
                    aria-label={t.bootLabel}
                    checked={settings.boot}
                    onCheckedChange={(v) => updateSettings({ boot: v })}
                  >
                    <Switch.Thumb className="switch-knob" />
                  </Switch.Root>
                </div>
              </div>

              <div className="panel">
                <PanelHead
                  icon={I.android}
                  title={t.apkPanelTitle}
                  sub={t.apkPanelSub}
                />
                <div className="setting-row">
                  <div>
                    <h3>{t.apkVersion}</h3>
                    <p>{t.apkDesc}</p>
                  </div>
                  <a className="btn btn-primary" href="/apk?v=8" download aria-label={t.apkAria}>
                    <Icon>{I.android}</Icon>
                    {t.apkBtn}
                  </a>
                </div>
              </div>

              <div className="panel">
                <PanelHead
                  icon={I.download}
                  title={t.navDownload}
                  sub={t.dlPanelSub}
                />
                <div className="setting-row">
                  <div>
                    <h3>{t.defFmtLabel}</h3>
                    <p>{t.defFmtDesc}</p>
                  </div>
                  <select
                    className="select"
                    aria-label={t.defFmtLabel}
                    value={settings.defaultFormat}
                    onChange={(e) => onDefaultFormatChange(e.target.value)}
                  >
                    <option value="best">best: {t.defFmtBest}</option>
                    <option value="mp4">mp4: Video MP4</option>
                    <option value="webm">webm: Video WebM</option>
                    <option value="mp3">mp3: {t.defFmtMp3}</option>
                  </select>
                </div>
              </div>

              <div className="panel">
                <PanelHead
                  icon={I.terminal}
                  title={t.navLog}
                  sub={t.logPanelSub2}
                />
                <div className="setting-row">
                  <div>
                    <h3>{t.autoScrollLabel}</h3>
                    <p>{t.autoScrollDesc}</p>
                  </div>
                  <Switch.Root
                    className="switch"
                    aria-label={t.autoScrollLabel}
                    checked={settings.autoScroll}
                    onCheckedChange={(v) => updateSettings({ autoScroll: v })}
                  >
                    <Switch.Thumb className="switch-knob" />
                  </Switch.Root>
                </div>
                <div className="setting-row">
                  <div>
                    <h3>{t.clearBeforeLabel}</h3>
                    <p>{t.clearBeforeDesc}</p>
                  </div>
                  <Switch.Root
                    className="switch"
                    aria-label={t.clearBeforeLabel}
                    checked={settings.clearBefore}
                    onCheckedChange={(v) => updateSettings({ clearBefore: v })}
                  >
                    <Switch.Thumb className="switch-knob" />
                  </Switch.Root>
                </div>
                <div className="panel-foot">
                  <span className="muted small">{t.savedNote}</span>
                  <button type="button" className="btn btn-secondary" onClick={resetSettings}>
                    {t.restoreBtn}
                  </button>
                </div>
              </div>
            </div>
          </Tabs.Content>
  );
}
