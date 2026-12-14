import type { FormatDto, InfoDto } from '../api';
import type { FmtRow, FmtTabName } from './types';

/**
 * Pure format logic (Single Responsibility): turn the server's format list
 * into the Y2Mate-style Audio/Video/Other table rows. No React in here,
 * so the same rules stay unit-testable and mirror the native APK's
 * MediaInfo implementation.
 *
 * Open/Closed: the tab list is data (FMT_TABS) and rowsForTab dispatches
 * through ROW_BUILDERS — adding a tab means adding a builder + config
 * entry, without touching the table component.
 */

/** Nhan cot File type kieu Y2Mate: "1080p (.mp4)" / "MP3 - 320kbps". */
export function fileTypeLabel(f: FormatDto): string {
  if (f.audio_only) {
    return f.tbr ? `${f.ext.toUpperCase()} - ${Math.round(f.tbr)}kbps` : f.note || f.ext.toUpperCase();
  }
  if (f.height) return `${f.height}p (.${f.ext})`;
  if (f.resolution && f.resolution !== 'unknown') return `${f.resolution} (.${f.ext})`;
  return f.note ? `${f.note} (.${f.ext})` : `${f.ext.toUpperCase()} (.${f.ext})`;
}

export function videoRows(formats: FormatDto[]): FmtRow[] {
  return formats
    .filter((f) => !f.audio_only && f.ext === 'mp4')
    .slice()
    .sort((a, b) => (b.height ?? 0) - (a.height ?? 0) || (b.filesize ?? 0) - (a.filesize ?? 0))
    .map((f) => ({ key: f.format_id, label: fileTypeLabel(f), spec: f.format_id }));
}

export function audioRows(formats: FormatDto[]): FmtRow[] {
  const audios = formats.filter((f) => f.audio_only);
  if (!audios.length) return [];
  const score = (f: FormatDto) =>
    (f.ext === 'mp3' ? 3 : f.ext === 'm4a' ? 2 : 1) * 1e12 + (f.tbr ?? 0) * 1e6 + (f.filesize ?? 0);
  const src = audios.slice().sort((x, y) => score(y) - score(x))[0];
  if (src.ext === 'mp3') {
    return [
      {
        key: src.format_id,
        label: src.tbr ? `MP3 - ${Math.round(src.tbr)}kbps` : 'MP3',
        spec: src.format_id,
      },
    ];
  }
  return [320, 256, 192, 128, 64].map((kbps) => ({
    key: `mp3-${kbps}`,
    label: `MP3 - ${kbps}kbps`,
    spec: `mp3:${src.format_id}:${kbps}`,
  }));
}

export function otherRows(formats: FormatDto[]): FmtRow[] {
  return formats
    .filter((f) => (f.audio_only ? f.ext !== 'mp3' : f.ext !== 'mp4'))
    .map((f) => ({ key: f.format_id, label: fileTypeLabel(f), spec: f.format_id }));
}

export const FMT_TABS: { id: FmtTabName; label: string }[] = [
  { id: 'audio', label: 'Audio' },
  { id: 'video', label: 'Video' },
  { id: 'other', label: 'Other' },
];

const ROW_BUILDERS: Record<FmtTabName, (formats: FormatDto[]) => FmtRow[]> = {
  video: videoRows,
  audio: audioRows,
  other: otherRows,
};

export function rowsForTab(formats: FormatDto[], tab: FmtTabName): FmtRow[] {
  return ROW_BUILDERS[tab](formats);
}

/** Tab to open first after a successful /api/info: video if any, else audio. */
export function initialTabFor(info: InfoDto): FmtTabName {
  if (info.formats.some((f) => !f.audio_only && f.ext === 'mp4')) return 'video';
  if (info.formats.some((f) => f.audio_only)) return 'audio';
  return 'other';
}

/** "uploader · duration · extractor" line under the title (non-empty parts). */
export function metaItemsFor(info: InfoDto | null, formatDuration: (sec: number | null) => string): string[] {
  if (!info) return [];
  return [info.uploader, info.duration != null ? formatDuration(info.duration) : '', info.extractor].filter(
    Boolean,
  ) as string[];
}
