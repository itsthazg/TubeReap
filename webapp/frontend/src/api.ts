/* Client cho API cua Rust server (xem webapp/src/main.rs). */

export interface FormatDto {
  format_id: string;
  ext: string;
  resolution: string;
  note: string;
  height: number | null;
  tbr: number | null;
  filesize: number | null;
  audio_only: boolean;
  protocol: string | null;
  selected: boolean;
}

export function formatBytes(n: number | null): string {
  if (n == null || Number.isNaN(n)) return '—';
  if (n < 1024) return `${n} B`;
  const units = ['KB', 'MB', 'GB'];
  let v = n / 1024;
  for (let i = 0; i < units.length; i++) {
    if (v < 1024 || i === units.length - 1) {
      return `${v.toFixed(v >= 100 ? 0 : 1)} ${units[i]}`;
    }
    v /= 1024;
  }
  return `${n} B`;
}

export interface ThumbnailDto {
  url: string;
  width: number | null;
  height: number | null;
}

export interface InfoDto {
  id: string;
  title: string;
  uploader: string | null;
  duration: number | null;
  thumbnail: string | null;
  thumbnails: ThumbnailDto[];
  webpage_url: string | null;
  extractor: string | null;
  best: string;
  formats: FormatDto[];
}

export interface HealthDto {
  status: string;
  version: string;
  uptime_secs: number;
}

async function jsonOrThrow(res: Response): Promise<unknown> {
  const data = (await res.json().catch(() => ({}))) as { error?: string };
  if (!res.ok) throw new Error(data.error ?? `HTTP ${res.status}`);
  return data;
}

/** POST /api/info — phan tich URL, tra metadata + danh sach format. */
export async function fetchInfo(url: string): Promise<InfoDto> {
  const res = await fetch('/api/info', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ url }),
  });
  return (await jsonOrThrow(res)) as InfoDto;
}

export function downloadUrl(url: string, format: string, probe = false): string {
  const q = `?url=${encodeURIComponent(url)}&format=${encodeURIComponent(format)}`;
  return `/api/download${q}${probe ? '&probe=1' : ''}`;
}

/**
 * Do truoc truoc khi tai that: server phan tich + mo nguon va bao loi
 * bang JSON, de viec tai khong bao gio luu nham mot tep loi.
 */
export async function probeDownload(url: string, format: string): Promise<void> {
  const res = await fetch(downloadUrl(url, format, true));
  if (!res.ok) await jsonOrThrow(res);
  if (res.body) await res.body.cancel().catch(() => undefined);
}

export async function fetchHealth(): Promise<HealthDto> {
  const res = await fetch('/api/health', { cache: 'no-store' });
  return (await jsonOrThrow(res)) as HealthDto;
}

/** Kiem tra URL o client, dung nguyen van thong diep cua thiet ke. */
export function validateUrl(raw: string): string | null {
  const url = raw.trim();
  if (!url) return 'Hãy nhập liên kết media trước khi tải.';
  let parsed: URL;
  try {
    parsed = new URL(url);
  } catch {
    return 'Hãy nhập một URL hợp lệ bắt đầu bằng https:// hoặc http://.';
  }
  if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
    return 'Hãy nhập một URL hợp lệ bắt đầu bằng https:// hoặc http://.';
  }
  return null;
}

export function hostOf(url: string): string {
  try {
    return new URL(url).host;
  } catch {
    return url;
  }
}

export function formatDuration(sec: number | null): string {
  if (sec == null || Number.isNaN(sec)) return '';
  const s = Math.max(0, Math.floor(sec));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const r = s % 60;
  const p = (n: number) => String(n).padStart(2, '0');
  return h > 0 ? `${h}:${p(m)}:${p(r)}` : `${m}:${p(r)}`;
}
