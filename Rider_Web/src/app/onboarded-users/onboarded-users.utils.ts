import { formatLocaleInZone } from 'rou-shared-lib';
import { EMPTY_VALUE } from './onboarded-users.constants';

/** Anything carrying an answers map -- a submission or an open review item. */
export interface HasAnswers {
  answers?: Record<string, unknown> | null;
}

/** Renders any answer value as display text ("—" when empty, JSON for objects/arrays). */
export function displayValue(value: unknown): string {
  if (value === null || value === undefined || value === '') return EMPTY_VALUE;
  return typeof value === 'object' ? JSON.stringify(value) : String(value);
}

export function answerText(source: HasAnswers, key: string): string {
  return displayValue(source.answers?.[key]);
}

/** 1536 -> "1.5 KB"; null/0 -> "—". */
export function formatBytes(bytes: number | null | undefined): string {
  if (!bytes) return EMPTY_VALUE;
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

export function formatDateTime(iso: string | null | undefined, zone?: string | null): string {
  if (!iso) return EMPTY_VALUE;
  return formatLocaleInZone(iso, 'datetime', {
    day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit',
  }, 'en-IN', zone);
}
