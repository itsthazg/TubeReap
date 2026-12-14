import type { ResolvedTheme, ThemeChoice } from './types';

export function systemTheme(): ResolvedTheme {
  try {
    return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
  } catch {
    return 'dark';
  }
}

export function resolveTheme(choice: ThemeChoice): ResolvedTheme {
  return choice === 'system' ? systemTheme() : choice;
}

/**
 * Ap theme thang len DOM + ghi cookie du phong. Goi ngay trong su kien bam
 * (khong cho React render xong) va du phong khi localStorage bi chan
 * (trinh duyet trong app/WebView hay che do rieng tu).
 */
export function applyThemeToDom(resolved: ResolvedTheme): void {
  document.documentElement.dataset.theme = resolved;
  const meta = document.querySelector('meta[name="theme-color"]');
  if (meta) meta.setAttribute('content', resolved === 'light' ? '#F2F2F4' : '#1D1D1D');
  // Bao cho trinh duyet biet trang dang o chu de nao de tat che do ep toi
  // (Samsung Internet/Chrome tu lap mau trang du nguoi dung da chon Sang).
  const scheme = document.querySelector('meta[name="color-scheme"]');
  if (scheme) scheme.setAttribute('content', resolved === 'light' ? 'only light' : 'dark');
  try {
    // Chi dat cookie sau khi nguoi dung da chap nhan banner (muc 01-C);
    // truoc do theme van dung tu localStorage/he thong.
    if (window.localStorage.getItem('tubereap-cookie-consent')) {
      document.cookie = `tubereap-theme=${resolved}; max-age=31536000; path=/; SameSite=Lax`;
    }
  } catch {
    /* cookie bi chan — localStorage van lo duoc */
  }
}

export function cookieTheme(): ThemeChoice | null {
  try {
    const m = document.cookie.match(/(?:^|;\s*)tubereap-theme=(light|dark|system)/);
    return m ? (m[1] as ThemeChoice) : null;
  } catch {
    return null;
  }
}

