import { CR_CONFIG_SUBJECT_TYPE } from './change-requests.constants';
import {
  ChangeRequestStatus,
  ChangeRequestView,
  ConfigSubject,
  DiffChange,
  DiffEntry,
  JsonLine,
  LineHighlight,
} from './change-requests.models';

/** Pure helpers of the change-request screens (no Angular, easy to test). */

const PLAIN_KEY = /^[A-Za-z_][A-Za-z0-9_-]*$/;
const INDENT = '  ';

/** `key|SCOPE|cityOrEmpty` of a CONFIG_SETTING request; null for other subject types or a malformed id. */
export function parseConfigSubject(subjectType: string, subjectId: string): ConfigSubject | null {
  if (subjectType !== CR_CONFIG_SUBJECT_TYPE) return null;
  const parts = subjectId.split('|');
  if (parts.length < 2 || !parts[0]) return null;
  return { key: parts[0], scope: parts[1], cityCode: parts[2] ? parts[2] : null };
}

/** Four-eyes: true when the request was made by one of the identities of the signed-in user. */
export function isMaker(request: Pick<ChangeRequestView, 'maker'>, userIds: readonly string[]): boolean {
  const maker = (request.maker ?? '').trim();
  return maker !== '' && userIds.some((id) => id.trim() === maker);
}

/** The reviewer may decide when the request is pending, they are not its maker and they hold the permission. */
export function canDecide(request: ChangeRequestView, userIds: readonly string[], hasPermission: boolean): boolean {
  return hasPermission && request.status === 'PENDING' && !isMaker(request, userIds);
}

/** Only the maker may withdraw, and only while pending. */
export function canWithdraw(request: ChangeRequestView, userIds: readonly string[]): boolean {
  return request.status === 'PENDING' && isMaker(request, userIds);
}

/** True for a comment with real content (non-blank after trim). */
export function hasText(value: string | null | undefined): boolean {
  return !!value && value.trim().length > 0;
}

/** User ids found in a JWT (`sub`, `userId`, `uid`), best effort; never throws. */
export function idsFromToken(token: string | null): string[] {
  if (!token) return [];
  try {
    const payload = token.split('.')[1];
    if (!payload) return [];
    const base64 = payload.replace(/-/g, '+').replace(/_/g, '/');
    const json = decodeURIComponent(
      atob(base64)
        .split('')
        .map((c) => '%' + c.charCodeAt(0).toString(16).padStart(2, '0'))
        .join(''),
    );
    const claims: unknown = JSON.parse(json);
    if (typeof claims !== 'object' || claims === null) return [];
    const record = claims as Record<string, unknown>;
    return ['sub', 'userId', 'uid']
      .map((k) => record[k])
      .filter((v): v is string => typeof v === 'string' && v.length > 0);
  } catch {
    return [];
  }
}

function childPath(parent: string, key: string): string {
  if (PLAIN_KEY.test(key)) return parent === '' ? key : `${parent}.${key}`;
  return `${parent}["${key.replace(/\\/g, '\\\\').replace(/"/g, '\\"')}"]`;
}

/** Pretty-prints `value` (2-space JSON) as lines tagged with the diff path they belong to (root = `$`). */
export function jsonLines(value: unknown): JsonLine[] {
  const lines: JsonLine[] = [];
  const walk = (v: unknown, path: string, depth: number, prefix: string, comma: string): void => {
    const pad = INDENT.repeat(depth);
    const at = path === '' ? '$' : path;
    if (Array.isArray(v)) {
      if (v.length === 0) {
        lines.push({ text: `${pad}${prefix}[]${comma}`, path: at });
        return;
      }
      lines.push({ text: `${pad}${prefix}[`, path: at });
      v.forEach((item, i) => walk(item, `${path}[${i}]`, depth + 1, '', i < v.length - 1 ? ',' : ''));
      lines.push({ text: `${pad}]${comma}`, path: at });
    } else if (typeof v === 'object' && v !== null) {
      const keys = Object.keys(v as Record<string, unknown>).sort();
      if (keys.length === 0) {
        lines.push({ text: `${pad}${prefix}{}${comma}`, path: at });
        return;
      }
      lines.push({ text: `${pad}${prefix}{`, path: at });
      keys.forEach((k, i) =>
        walk((v as Record<string, unknown>)[k], childPath(path, k), depth + 1, `${JSON.stringify(k)}: `, i < keys.length - 1 ? ',' : ''),
      );
      lines.push({ text: `${pad}}${comma}`, path: at });
    } else {
      lines.push({ text: `${pad}${prefix}${JSON.stringify(v ?? null)}${comma}`, path: at });
    }
  };
  walk(value, '', 0, '', '');
  return lines;
}

function covers(entryPath: string, linePath: string): boolean {
  return (
    entryPath === '$' ||
    linePath === entryPath ||
    linePath.startsWith(`${entryPath}.`) ||
    linePath.startsWith(`${entryPath}[`)
  );
}

/**
 * Highlight of a line in the Before (`side = 'before'`) or After panel: REMOVED shows only before, ADDED only
 * after, CHANGED on both sides.
 */
export function lineHighlight(linePath: string, entries: readonly DiffEntry[], side: 'before' | 'after'): LineHighlight {
  for (const entry of entries) {
    if (!covers(entry.path, linePath)) continue;
    const change: DiffChange = entry.change;
    if (change === 'CHANGED') return 'changed';
    if (change === 'REMOVED' && side === 'before') return 'removed';
    if (change === 'ADDED' && side === 'after') return 'added';
  }
  return '';
}

/** JSON text of a diff value for the table (`undefined` shows as an em dash handled by the template). */
export function diffValueText(value: unknown): string {
  if (value === undefined) return '';
  return JSON.stringify(value) ?? '';
}

/** Statuses after which nothing more happens (no refresh/polling needed). */
export function isTerminal(status: ChangeRequestStatus): boolean {
  return status === 'APPLIED' || status === 'REJECTED' || status === 'WITHDRAWN' || status === 'STALE';
}
