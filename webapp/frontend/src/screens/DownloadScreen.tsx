import type { ReactNode } from 'react';
import { Tabs, Accordion } from '@animate-ui/react/primitives/radix-ui';
import { motion, AnimatePresence } from 'motion/react';
import { formatDuration, hostOf, type InfoDto } from '../api';
import { Icon, I } from '../components/Icon';
import { PanelHead, StatusBadge, MotionButton } from '../components/primitives';
import { FMT_TABS, metaItemsFor, rowsForTab } from '../lib/formats';
import type { Strings } from '../lib/strings';
import type { BusyKind, FmtRow, FmtTabName, LegalKind, Screen, StatusKind } from '../lib/types';

/** Y2Mate-style format table: File type | Format | Action (green Download). */
function FormatTable({
  t,
  rows,
  emptyText,
  busy,
  downloadingFormat,
  onDownload,
  reduceMotion,
}: {
  t: Strings;
  rows: FmtRow[];
  emptyText: string;
  busy: BusyKind;
  downloadingFormat: string | null;
  onDownload: (spec: string) => void;
  reduceMotion: boolean;
}) {
  if (rows.length === 0) return <p className="fmt-empty">{emptyText}</p>;
  return (
    <div className="fmt-table-wrap">
      <table className="fmt-table">
        <colgroup>
          <col style={{ width: '44%' }} />
          <col style={{ width: '18%' }} />
          <col style={{ width: '38%' }} />
        </colgroup>
        <thead>
          <tr>
            <th>File type</th>
            <th>Format</th>
            <th>Action</th>
          </tr>
        </thead>
        <tbody>
          {rows.map((row) => {
            const busyThis = downloadingFormat === row.spec;
            return (
              <tr key={row.key}>
                <td className="fmt-type">{row.label}</td>
                <td className="fmt-auto">Auto</td>
                <td>
                  <motion.button
                    type="button"
                    className="btn btn-download"
                    disabled={busy !== null}
                    whileTap={reduceMotion ? undefined : { scale: 0.98 }}
                    transition={{ duration: 0.12, ease: 'easeOut' }}
                    onClick={() => onDownload(row.spec)}
                  >
                    {busyThis ? (
                      <span className="spinner" aria-hidden="true" />
                    ) : (
                      <Icon>{I.download}</Icon>
                    )}
                    {busyThis ? t.downloading : 'Download'}
                  </motion.button>
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}

const TAB_ICONS: Record<FmtTabName, ReactNode> = {
  audio: I.audio,
  video: I.video,
  other: I.plus,
};

export interface DownloadScreenProps {
  t: Strings;
  url: string;
  setUrl: (value: string) => void;
  urlError: string | null;
  setUrlError: (value: string | null) => void;
  pasteFromClipboard: () => void;
  handleFetchInfo: () => void;
  busy: BusyKind;
  info: InfoDto | null;
  fmtTab: FmtTabName;
  setFmtTab: (tab: FmtTabName) => void;
  downloadingFormat: string | null;
  handleDownload: (spec?: string) => void;
  progressText: string;
  justDone: boolean;
  status: { kind: StatusKind; text: string };
  setScreen: (screen: Screen) => void;
  setLegalOpen: (kind: LegalKind | null) => void;
  reduceMotion: boolean;
}

export function DownloadScreen(props: DownloadScreenProps) {
  const { t, url, setUrl, urlError, setUrlError, pasteFromClipboard, handleFetchInfo, busy, info, fmtTab, setFmtTab, downloadingFormat, handleDownload, progressText, justDone, status, setScreen, setLegalOpen, reduceMotion } = props;
  const metaItems = metaItemsFor(info, formatDuration);
  const fmtRows = info ? rowsForTab(info.formats, fmtTab) : [];
  const fmtEmptyText =
    fmtTab === 'video' ? t.fmtEmptyVideo : fmtTab === 'audio' ? t.fmtEmptyAudio : t.fmtEmptyOther;
  return (
<Tabs.Content value="download" className="tab-panel">
            <div className="intro">
              <div>
                <h1 id="downloadTitle" tabIndex={-1}>
                  {t.dlTitle}
                </h1>
                <p className="desc">{t.dlDesc}</p>
              </div>
            </div>

            <div className="stack">
              <div className="panel">
                <PanelHead icon={I.sliders} title={t.setupTitle} sub={t.setupSub} />
                <div className="fields">
                  <div className="field">
                    <label htmlFor="urlInput">{t.urlLabel}</label>
                    <div className="input-group input-group-lg">
                      <span className="input-icon">
                        <Icon>{I.link}</Icon>
                      </span>
                      <input
                        id="urlInput"
                        className="mono"
                        type="url"
                        inputMode="url"
                        autoComplete="off"
                        spellCheck={false}
                        placeholder={t.urlPlaceholder}
                        value={url}
                        aria-describedby={urlError ? 'urlError' : undefined}
                        onChange={(e) => {
                          setUrl(e.target.value);
                          if (urlError) setUrlError(null);
                        }}
                        onKeyDown={(e) => {
                          if (e.key === 'Enter') {
                            e.preventDefault();
                            void handleFetchInfo();
                          }
                        }}
                      />
                      <button
                        type="button"
                        className="paste-btn"
                        disabled={busy !== null}
                        onClick={() => void pasteFromClipboard()}
                      >
                        <Icon>{I.clipboard}</Icon>
                        {t.paste}
                      </button>
                    </div>
                    {urlError && (
                      <p className="field-error" id="urlError" role="alert">
                        {urlError}
                      </p>
                    )}
                  </div>

                  <div className="field">
                    <MotionButton
                      type="button"
                      className="btn btn-start"
                      disabled={busy !== null}
                      whileTap={reduceMotion ? undefined : { scale: 0.98 }}
                      onClick={() => void handleFetchInfo()}
                    >
                      {busy === 'info' ? (
                        <span className="spinner spinner-light" aria-hidden="true" />
                      ) : (
                        <Icon>{I.arrow}</Icon>
                      )}
                      {busy === 'info' ? t.converting : t.startBtn}
                    </MotionButton>
                    <p className="y2-terms">
                      {t.termsPre}<button type="button" className="y2-terms-link" onClick={() => setLegalOpen('terms')}>{t.termsLink}</button>{t.termsPost}
                    </p>
                  </div>

                  {info && (
                    <motion.div
                      className="meta-card"
                      initial={reduceMotion ? false : { opacity: 0, y: 6 }}
                      animate={{ opacity: 1, y: 0 }}
                      transition={{ duration: 0.25 }}
                    >
                      {info.thumbnail ? (
                        <img src={info.thumbnail} alt={info.title || ''} referrerPolicy="no-referrer" />
                      ) : null}
                      <div className="meta-text">
                        <h3>{info.title || t.noTitle}</h3>
                        <p className="meta-line">
                          {metaItems.map((part) => (
                            <span key={part}>{part}</span>
                          ))}
                        </p>
                        <p className="meta-extra">
                          {info.webpage_url ? hostOf(info.webpage_url) : ''}
                        </p>
                      </div>
                    </motion.div>
                  )}

                                    <AnimatePresence initial={false}>
                    {info && (
                      <motion.div
                        className="format-block"
                        key="format-block"
                        initial={reduceMotion ? { opacity: 0 } : { opacity: 0, y: 8 }}
                        animate={{ opacity: 1, y: 0 }}
                        exit={reduceMotion ? { opacity: 0 } : { opacity: 0, y: 6 }}
                        transition={{ duration: 0.25, ease: [0.22, 1, 0.36, 1] }}
                      >
                        <p className="format-block-text">
                          {t.fmtBlockText}
                        </p>
                        {info ? (
                          <div className="fmt-tabs">
                            <div className="fmt-tablist" role="tablist" aria-label={t.fmtGroupAria}>
                              {FMT_TABS.map((tabDef) => (
                                <button
                                  key={tabDef.id}
                                  type="button"
                                  role="tab"
                                  aria-selected={fmtTab === tabDef.id}
                                  className="fmt-tab"
                                  onClick={() => setFmtTab(tabDef.id)}
                                >
                                  <Icon>{TAB_ICONS[tabDef.id]}</Icon>
                                  {tabDef.label}
                                </button>
                              ))}
                            </div>
                            <FormatTable
                              t={t}
                              rows={fmtRows}
                              emptyText={fmtEmptyText}
                              busy={busy}
                              downloadingFormat={downloadingFormat}
                              onDownload={handleDownload}
                              reduceMotion={reduceMotion}
                            />
                          </div>
                        ) : (
                          <p className="fmt-empty">
                            {t.fmtEmptyStart}
                          </p>
                        )}
                      </motion.div>
                    )}
                  </AnimatePresence>

                  <AnimatePresence>
                    {(busy || justDone) && (
                      <motion.div
                        className="progress-wrap"
                        aria-busy={busy !== null}
                        key="progress"
                        initial={{ opacity: 0 }}
                        animate={{ opacity: 1 }}
                        exit={{ opacity: 0 }}
                      >
                        <div
                          className="progress-track"
                          role="progressbar"
                          aria-valuemin={0}
                          aria-valuemax={100}
                          aria-valuenow={justDone && !busy ? 100 : 50}
                        >
                          <span className={justDone && !busy ? 'progress-bar done' : 'progress-bar'} />
                        </div>
                        <p className={justDone && !busy ? 'progress-text done' : 'progress-text'}>
                          {progressText}
                        </p>
                      </motion.div>
                    )}
                  </AnimatePresence>
                </div>

              </div>

              <div className="panel">
                <PanelHead icon={I.info} title={t.notesTitle} sub={t.notesSub} />
                <div className="notes">
                  <div className="note">
                    <h3>{t.note1Title}</h3>
                    <p>{t.note1Text}</p>
                  </div>
                  <div className="note">
                    <h3>{t.note2Title}</h3>
                    <p>
                      {t.note2Text}
                    </p>
                  </div>
                </div>
                <div className="panel-foot">
                  <StatusBadge {...status} />
                  <button type="button" className="link-btn" onClick={() => setScreen('log')}>
                    {t.viewLog}
                  </button>
                </div>
              </div>

              <section className="y2-section" aria-labelledby="y2HowTitle">
                <h2 className="y2-h2" id="y2HowTitle">
                  {t.howTitle}
                </h2>
                <div className="y2-steps">
                  {t.steps.map(([title, desc], i) => (
                    <div className="panel y2-step" key={title}>
                      <span className="y2-step-num">{i + 1}</span>
                      <h3>{title}</h3>
                      <p>{desc}</p>
                    </div>
                  ))}
                </div>
              </section>

              <section className="y2-section" aria-labelledby="y2AdvTitle">
                <h2 className="y2-h2" id="y2AdvTitle">
                  {t.advTitle}
                </h2>
                <div className="y2-adv-grid">
                  {[I.check, I.bolt, I.user, I.layers, I.download, I.monitor].map((icon, i) => {
                      const [title, desc] = t.adv[i];
                      return (
                    <div className="panel y2-adv" key={title}>
                      <span className="panel-icon">
                        <Icon>{icon}</Icon>
                      </span>
                      <h3>{title}</h3>
                      <p>{desc}</p>
                    </div>
                      );
                    })}
                </div>
              </section>

              <section className="y2-section" aria-labelledby="y2FaqTitle">
                <h2 className="y2-h2" id="y2FaqTitle">
                  {t.faqTitle}
                </h2>
                <Accordion.Root type="single" collapsible className="faq-list">
                  {t.faqs.map(([q, a], i) => (
                    <Accordion.Item value={`q${i}`} className="faq-item" key={q}>
                      <Accordion.Header asChild>
                        <h3>
                          <Accordion.Trigger className="faq-q">
                            <span>{q}</span>
                            <Icon>{I.chevron}</Icon>
                          </Accordion.Trigger>
                        </h3>
                      </Accordion.Header>
                      <Accordion.Content className="faq-a">
                        <div className="faq-a-inner">{a}</div>
                      </Accordion.Content>
                    </Accordion.Item>
                  ))}
                </Accordion.Root>
              </section>
            </div>
          </Tabs.Content>
  );
}
