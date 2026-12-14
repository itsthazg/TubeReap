import { Icon, I } from './Icon';
import type { LegalKind } from '../lib/types';
import type { Strings } from '../lib/strings';

export function Footer({
  t,
  serverVersion,
  setLegalOpen,
}: {
  t: Strings;
  serverVersion: string;
  setLegalOpen: (kind: LegalKind) => void;
}) {
  return (
<footer className="app-footer">
            <span>
              <strong>TubeReap</strong>
            </span>
            <span className="footer-right">
              <Icon>{I.code}</Icon>
              {t.footerRust}
              <a className="footer-terms" href="/apk?v=7" download>
                {t.footerApk}
              </a>
              <button type="button" className="footer-terms" onClick={() => setLegalOpen('terms')}>
                {t.termsLink}
              </button>
              <button type="button" className="footer-terms" onClick={() => setLegalOpen('privacy')}>
                {t.footerPrivacy}
              </button>
              <button type="button" className="footer-terms" onClick={() => setLegalOpen('cookies')}>
                {t.footerCookies}
              </button>
              {serverVersion && <span className="muted">{serverVersion}</span>}
            </span>
          </footer>
  );
}
