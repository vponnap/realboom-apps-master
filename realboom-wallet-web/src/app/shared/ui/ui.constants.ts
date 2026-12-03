/** Visual tone of a status badge. Map each domain status code to one of these in the screen's constants file. */
export type StatusTone = 'success' | 'warning' | 'danger' | 'info' | 'neutral';

export const DEFAULT_STATUS_TONE: StatusTone = 'neutral';

/** Tone for a status code through a screen-owned map, falling back to neutral for unknown codes. */
export function statusTone(map: Readonly<Record<string, StatusTone>>, code: string | null | undefined): StatusTone {
  return code && Object.hasOwn(map, code) ? map[code] : DEFAULT_STATUS_TONE;
}

/** Page-size choices offered by the pager unless a screen passes its own. */
export const DEFAULT_PAGE_SIZE_OPTIONS: readonly number[] = [10, 20, 50, 100];
export const DEFAULT_PAGE_SIZE = 20;

/** Drawer widths in px (capped at 100vw on small screens). */
export const DRAWER_DEFAULT_WIDTH = 480;

/** One row of {@link KeyValueList}. Either `labelKey` (translated) or `label` (already localised). */
export interface KeyValueItem {
  labelKey?: string;
  label?: string;
  /** Rendered text; null/undefined/'' render the em-dash placeholder. API data is never translated. */
  value: string | number | null | undefined;
  /** Monospace (ids, transaction numbers). */
  mono?: boolean;
  /** Show a copy-to-clipboard button. */
  copyable?: boolean;
  /** Optional tone: renders the value as a status badge. */
  tone?: StatusTone;
}
