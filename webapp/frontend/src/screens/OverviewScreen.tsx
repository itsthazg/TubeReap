import { Tabs } from '@animate-ui/react/primitives/radix-ui';
import { motion } from 'motion/react';
import { Icon, I } from '../components/Icon';
import { MotionButton, StatusBadge } from '../components/primitives';
import type { Strings } from '../lib/strings';
import type { LogEntry, Screen, StatusKind } from '../lib/types';

export interface OverviewScreenProps {
  t: Strings;
  locale: string;
  counts: { sent: number; errors: number };
  logEntries: LogEntry[];
  status: { kind: StatusKind; text: string };
  reduceMotion: boolean;
  setScreen: (screen: Screen) => void;
}

export function OverviewScreen({ t, locale, counts, logEntries, status, reduceMotion, setScreen }: OverviewScreenProps) {
  const recent = [...logEntries].slice(-3).reverse();
  return (
<Tabs.Content value="overview" className="tab-panel">
            <div className="intro">
              <div>
                <h1 id="overviewTitle" tabIndex={-1}>
                  {t.ovTitle}
                </h1>
                <p className="desc">{t.ovDesc}</p>
              </div>
              <StatusBadge {...status} />
            </div>

            <div className="panel-hero">
              <div className="hero-copy">
                <h2>{t.heroTitle}</h2>
                <p>{t.heroText}</p>
                <div className="hero-actions">
                  <MotionButton
                    type="button"
                    className="btn btn-primary"
                    whileTap={reduceMotion ? undefined : { scale: 0.98 }}
                    onClick={() => setScreen('download')}
                  >
                    <Icon>{I.download}</Icon>
                    {t.heroBtn}
                  </MotionButton>
                  <a className="btn btn-secondary" href="/apk?v=8" download aria-label={t.apkAria}>
                    <Icon>{I.android}</Icon>
                    {t.apkBtn}
                  </a>
                </div>
              </div>
              <div className="hero-tile" aria-hidden="true">
                <span className="hero-grid-overlay" />
                <motion.img
                  src="/favicon.png"
                  alt=""
                  animate={reduceMotion ? undefined : { y: [0, -6, 0] }}
                  transition={{ duration: 4, repeat: Infinity, ease: 'easeInOut' }}
                />
              </div>
            </div>

            <div className="metrics">
              <div className="metric panel">
                <span className="metric-icon ok">
                  <Icon>{I.check}</Icon>
                </span>
                <span className="metric-value">{counts.sent.toLocaleString(locale)}</span>
                <span className="metric-label">{t.mSent}</span>
                <span className="metric-note">{t.mSentNote}</span>
              </div>
              <div className="metric panel">
                <span className="metric-icon warn">
                  <Icon>{I.alert}</Icon>
                </span>
                <span className="metric-value">{counts.errors.toLocaleString(locale)}</span>
                <span className="metric-label">{t.mErrors}</span>
                <span className="metric-note">{t.mErrorsNote}</span>
              </div>
              <div className="metric panel">
                <span className="metric-icon">
                  <Icon>{I.terminal}</Icon>
                </span>
                <span className="metric-value">{logEntries.length.toLocaleString(locale)}</span>
                <span className="metric-label">{t.mLogs}</span>
                <span className="metric-note">{t.mLogsNote}</span>
              </div>
            </div>

            <div className="panel">
              <div className="panel-head simple">
                <div>
                  <h2 className="panel-title">{t.actTitle}</h2>
                  <p className="panel-sub">{t.actSub}</p>
                </div>
                <button type="button" className="link-btn" onClick={() => setScreen('log')}>
                  {t.viewLog}
                  <Icon>{I.arrow}</Icon>
                </button>
              </div>
              <ul className="activity-list">
                {recent.length === 0 ? (
                  <li className="activity-empty">{t.logEmpty}</li>
                ) : (
                  recent.map((entry, idx) => (
                    <motion.li
                      key={`${entry.time}-${entry.text}-${idx}`}
                      className="activity-row"
                      initial={reduceMotion ? false : { opacity: 0, y: 4 }}
                      animate={{ opacity: 1, y: 0 }}
                      transition={{ duration: 0.2 }}
                    >
                      <span
                        className={`activity-icon${entry.kind === 'info' ? '' : ` kind-${entry.kind}`}`}
                      >
                        <Icon>{entry.kind === 'ok' ? I.check : entry.kind === 'warn' ? I.alert : I.info}</Icon>
                      </span>
                      <span className="activity-text">{entry.text}</span>
                      <span className="activity-time">{entry.time}</span>
                    </motion.li>
                  ))
                )}
              </ul>
            </div>
          </Tabs.Content>
  );
}
