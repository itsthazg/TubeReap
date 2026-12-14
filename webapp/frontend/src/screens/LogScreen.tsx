import { useEffect, useRef } from 'react';
import { Tabs, Accordion } from '@animate-ui/react/primitives/radix-ui';
import { Icon, I } from '../components/Icon';
import { StatusBadge } from '../components/primitives';
import { KIND_LABEL } from '../lib/constants';
import type { Strings } from '../lib/strings';
import type { LogEntry, StatusKind } from '../lib/types';

export interface LogScreenProps {
  t: Strings;
  logEntries: LogEntry[];
  status: { kind: StatusKind; text: string };
  autoScroll: boolean;
  originalUrl: string | null;
  copyFeedback: string;
  onClearLog: () => void;
  onCopyOutput: () => void;
}

export function LogScreen({ t, logEntries, status, autoScroll, originalUrl, copyFeedback, onClearLog, onCopyOutput }: LogScreenProps) {
  const logViewRef = useRef<HTMLDivElement | null>(null);
  useEffect(() => {
    if (autoScroll && logViewRef.current) {
      logViewRef.current.scrollTop = logViewRef.current.scrollHeight;
    }
  }, [logEntries, autoScroll]);
  return (
<Tabs.Content value="log" className="tab-panel">
            <div className="intro">
              <div>
                <h1 id="logTitle" tabIndex={-1}>
                  {t.logTitle}
                </h1>
                <p className="desc">{t.logDesc}</p>
              </div>
            </div>

            <div className="panel">
              <Accordion.Root type="single" collapsible defaultValue="log">
                <Accordion.Item value="log">
                  <Accordion.Header asChild>
                    <div className="panel-head no-border">
                      <span className="panel-icon">
                        <Icon>{I.terminal}</Icon>
                      </span>
                      <div>
                        <h2 className="panel-title">{t.logPanelTitle}</h2>
                        <p className="panel-sub">{t.logPanelSub}</p>
                      </div>
                      <span style={{ marginLeft: 'auto' }}>
                        <StatusBadge {...status} />
                      </span>
                      <Accordion.Trigger
                        className="icon-square"
                        aria-label={t.logCollapseAria}
                      >
                        <Icon>{I.chevron}</Icon>
                      </Accordion.Trigger>
                    </div>
                  </Accordion.Header>
                  <Accordion.Content className="log-accordion-content">
                    <div id="logBody">
                      <div className="log-toolbar">
                        <span className="log-session-label">{t.logSession}</span>
                        <button
                          type="button"
                          className="ghost-btn"
                          disabled={logEntries.length === 0}
                          onClick={onClearLog}
                        >
                          <Icon>{I.trash}</Icon>
                          {t.logClear}
                        </button>
                      </div>
                      <div
                        className="log-view"
                        ref={logViewRef}
                        role="log"
                        aria-live="polite"
                        aria-label={t.logPanelTitle}
                      >
                        {logEntries.length === 0 ? (
                          <p className="log-empty">{t.logEmpty}</p>
                        ) : (
                          logEntries.map((entry, idx) => (
                            <div className="log-line" key={`${entry.time}-${idx}`}>
                              <span className="log-time">{entry.time}</span>
                              <span className={`log-kind kind-${entry.kind}`}>
                                {KIND_LABEL[entry.kind]}
                              </span>
                              <span className="log-text">{entry.text}</span>
                            </div>
                          ))
                        )}
                      </div>
                      {originalUrl && (
                        <p className="open-original">
                          <a href={originalUrl} target="_blank" rel="noopener noreferrer">
                            {t.openOriginal}
                            <Icon>{I.external}</Icon>
                          </a>
                        </p>
                      )}
                    </div>
                  </Accordion.Content>
                </Accordion.Item>
              </Accordion.Root>

              <div className="panel-foot output-foot">
                <span className="output-icon">
                  <Icon>{I.folder}</Icon>
                </span>
                <div className="output-text">
                  <span className="output-title">
                    {t.outTitle} <span className="muted">· {t.outBrowser}</span>
                  </span>
                  <span className="output-path mono">
                    {t.outPath}
                  </span>
                </div>
                <button
                  type="button"
                  className="icon-square"
                  aria-label={t.copyAddrAria}
                  onClick={() => void onCopyOutput()}
                >
                  <Icon>{I.copy}</Icon>
                </button>
                {copyFeedback && (
                  <span className="copy-feedback" role="status">
                    {copyFeedback}
                  </span>
                )}
              </div>
            </div>
          </Tabs.Content>
  );
}
