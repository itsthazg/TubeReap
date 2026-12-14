import { AnimatePresence, motion } from 'motion/react';
import type { Strings } from '../lib/strings';
import type { LegalKind } from '../lib/types';

/** Boot splash: logo + sliding bar for ~1s (dismissed by App's timer). */
export function BootScreen({
  visible,
  t,
  onDismiss,
}: {
  visible: boolean;
  t: Strings;
  onDismiss: () => void;
}) {
  return (
    <AnimatePresence>
      {visible && (
<motion.div
            className="boot"
            role="status"
            aria-label={t.bootCaption}
            initial={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.3, ease: [0.3, 0, 1, 1] }}
            onClick={onDismiss}
          >
            <img className="boot-icon" src="/favicon.png" alt="" />
            <div className="boot-track" aria-hidden="true">
              <span className="boot-bar" />
            </div>
            <p className="boot-caption">{t.bootCaption}</p>
          </motion.div>
      )}
    </AnimatePresence>
  );
}

export function ForcedDarkBanner({
  browser,
  t,
  onClose,
}: {
  browser: 'samsung' | 'coccoc';
  t: Strings;
  onClose: () => void;
}) {
  return (
<div className="samsung-banner-wrap">
          <div className="samsung-banner" role="note">
            <div>
              <strong>
                {browser === 'samsung' ? 'Samsung Internet' : 'Cốc Cốc'}{' '}
                {t.bannerForcing}
              </strong>{' '}
              {t.bannerBody}{' '}
              {browser === 'samsung' ? (
                <>
                  {t.bannerSamsungMid} <code>internet://flags#force-dark-behavior</code>{' '}
                  {t.bannerSamsungMid2} <b>Prefer Media Query Over Force Dark</b>{' '}
                  {t.bannerSamsungPost}
                </>
              ) : (
                <>
                  {t.bannerCocPre} <b>{t.bannerCocMenu}</b> {t.bannerCocMid} <b>{t.bannerCocBold}</b>{' '}
                  {t.bannerCocPost}
                </>
              )}
            </div>
            <button
              type="button"
              className="icon-square"
              aria-label={t.bannerClose}
              onClick={onClose}
            >
              <svg viewBox="0 0 24 24" aria-hidden="true">
                <path d="M6 6l12 12M18 6L6 18" />
              </svg>
            </button>
          </div>
        </div>
  );
}

export function CookieBanner({
  accepted,
  t,
  reduceMotion,
  onAcceptCookies,
  onLearnCookies,
}: {
  accepted: boolean;
  t: Strings;
  reduceMotion: boolean;
  onAcceptCookies: () => void;
  onLearnCookies: () => void;
}) {
  return (
    <AnimatePresence>
      {!accepted && (
<motion.div
            className="cookie-banner"
            role="region"
            aria-label={t.cookieTitle}
            initial={reduceMotion ? { opacity: 0 } : { opacity: 0, y: 16 }}
            animate={{ opacity: 1, y: 0 }}
            exit={reduceMotion ? { opacity: 0 } : { opacity: 0, y: 12 }}
            transition={{ duration: 0.28, ease: [0.22, 1, 0.36, 1] }}
          >
            <p>{t.cookieBannerText}</p>
            <div className="cookie-banner-actions">
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={onLearnCookies}
              >
                {t.cookieLearn}
              </button>
              <button
                type="button"
                className="btn btn-download btn-sm"
                onClick={onAcceptCookies}
              >
                {t.cookieAccept}
              </button>
            </div>
          </motion.div>
      )}
    </AnimatePresence>
  );
}

export function LegalDialog({
  kind,
  t,
  reduceMotion,
  onClose,
}: {
  kind: LegalKind | null;
  t: Strings;
  reduceMotion: boolean;
  onClose: () => void;
}) {
  return (
    <AnimatePresence>
      {kind && (
        <>
<motion.div
              className="dialog-overlay"
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              exit={{ opacity: 0 }}
              transition={{ duration: 0.2 }}
              onClick={onClose}
            />
            <motion.div
              className="dialog-content"
              role="dialog"
              aria-modal="true"
              aria-label={kind === 'terms' ? t.termsTitle : kind === 'privacy' ? t.privacyTitle : t.cookieTitle}
              initial={reduceMotion ? { opacity: 0 } : { opacity: 0, y: 14, scale: 0.98 }}
              animate={{ opacity: 1, y: 0, scale: 1 }}
              exit={
                reduceMotion
                  ? { opacity: 0 }
                  : { opacity: 0, y: 10, scale: 0.98, transition: { duration: 0.2, ease: [0.3, 0, 1, 1] } }
              }
              transition={{ duration: 0.32, ease: [0, 0, 0, 1] }}
            >
              <div className="dialog-head">
                <h2>{kind === 'terms' ? t.termsTitle : kind === 'privacy' ? t.privacyTitle : t.cookieTitle}</h2>
                <button
                  type="button"
                  className="icon-square"
                  aria-label={t.termsClose}
                  onClick={onClose}
                >
                  <svg viewBox="0 0 24 24" aria-hidden="true">
                    <path d="M6 6l12 12M18 6L6 18" />
                  </svg>
                </button>
              </div>
              <div className="dialog-body">
                {(kind === 'terms' ? t.termsSections : kind === 'privacy' ? t.privacySections : t.cookieSections).map(([heading, body]) => (
                  <section key={heading}>
                    <h3>{heading}</h3>
                    <p>{body}</p>
                  </section>
                ))}
                <p className="muted small dialog-updated">{t.termsUpdated}</p>
              </div>
            </motion.div>
        </>
      )}
    </AnimatePresence>
  );
}
