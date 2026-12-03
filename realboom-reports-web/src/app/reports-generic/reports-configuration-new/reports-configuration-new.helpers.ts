import { isValidCron } from 'cron-validator';
import { MultiCollectionHeaderColumns, SearchFilterRequest } from '../../shared/model';

/**
 * Pure helpers of the report configuration screen. Each one is the behaviour the original component had inline,
 * moved here unchanged so it can be unit tested.
 */

/** Length of the compact cron form the screen accepts without spaces ("000000" becomes "0 0 0 0 0 0"). */
const COMPACT_CRON_LENGTH = 6;

/**
 * Prepares what the user typed into the cron field: trims it, spreads a compact 6 character expression into six
 * fields and collapses repeated spaces. Returns `null` when the text can never be valid (digits/asterisks without
 * spaces that are not exactly six characters long).
 */
export function normalizeCronInput(input: string): string | null {
  let cron = input.trim();
  if (/^[0-9*]+$/.test(cron) && !cron.includes(' ')) {
    if (cron.length === COMPACT_CRON_LENGTH) {
      cron = cron.split('').join(' ');
    } else {
      return null;
    }
  }
  return cron.replace(/\s+/g, ' ');
}

/** Cron check with seconds and aliases (JAN, MON, ...) allowed, as the scheduler expects. */
export function isValidCronExpression(cron: string): boolean {
  return isValidCron(cron, { alias: true, seconds: true });
}

/** A transaction rule row as edited on the (summary) report screen. */
export interface TransactionRuleRow {
  transactionType?: string;
  types: string[];
  status: string[];
}

/**
 * Summary reports need every rule to have a transaction type, at least one type and at least one status; other report
 * types have no rules. Mirrors the original check over every rule list.
 */
export function areTransactionRulesInvalidFor(reportType: string, ruleLists: ReadonlyArray<ReadonlyArray<TransactionRuleRow> | undefined> | undefined): boolean {
  if (reportType !== 'SUMMARY') {
    return false;
  }
  for (let i = 0; i < (ruleLists?.length ?? 0); i++) {
    const rules = ruleLists?.[i];
    for (let ir = 0; ir < (rules?.length ?? 0); ir++) {
      const rule = rules![ir];
      if (!rule.transactionType || rule.transactionType === '') return true;
      if (rule.types.length === 0) return true;
      if (rule.status.length === 0) return true;
    }
  }
  return false;
}

/**
 * Groups "collection.field" column keys by collection, labelling each field with `labelMap[fullKey]` (or the field
 * name). Returns `null` when the selection is not an array (the caller logs and falls back to an empty map).
 */
export function groupColumnsByCollection(
  selected: unknown,
  labelMap: Record<string, string>,
): MultiCollectionHeaderColumns | null {
  if (!Array.isArray(selected)) {
    return null;
  }
  const result: MultiCollectionHeaderColumns = {};
  (selected as string[]).forEach((fullKey) => {
    const [collection, field] = fullKey.split('.');
    if (!collection || !field) return;
    result[collection] = result[collection] ?? {};
    result[collection][field] = labelMap[fullKey] ?? field;
  });
  return result;
}

/** Fields flagged with `flag` (for example `amountGroup` / `dateGroup`) as `{ fieldName: headerName }`. */
export function pickFlaggedFieldLabels(
  fieldConfigs: ReadonlyArray<Record<string, unknown>>,
  flag: 'amountGroup' | 'dateGroup',
): Record<string, string> {
  return fieldConfigs
    .filter((fc) => fc[flag] === true)
    .reduce((acc: Record<string, string>, fc) => {
      acc[fc['fieldName'] as string] = fc['headerName'] as string;
      return acc;
    }, {});
}

/** DATE and DATETIME stay as they are; everything else (and an unknown field) is treated as STRING. */
export function resolveDateFieldType(
  dateFieldName: string | undefined,
  metaList: ReadonlyArray<{ fieldName?: string; dataType?: string }> = [],
): string {
  if (!dateFieldName || !metaList.length) {
    return 'STRING';
  }
  const meta = metaList.find((f) => f.fieldName === dateFieldName);
  if (!meta || !meta.dataType) {
    return 'STRING';
  }
  switch (meta.dataType.toUpperCase()) {
    case 'DATE':
      return 'DATE';
    case 'DATETIME':
      return 'DATETIME';
    default:
      return 'STRING';
  }
}

/** Splits one CSV line on commas outside quotes; a doubled quote inside quotes is a literal quote. */
export function safeSplitCsvLine(line: string): string[] {
  const result: string[] = [];
  let current = '';
  let inQuotes = false;
  for (let i = 0; i < line.length; i++) {
    const char = line[i];
    if (char === '"' && line[i + 1] === '"') {
      current += '"';
      i++;
    } else if (char === '"') {
      inQuotes = !inQuotes;
    } else if (char === ',' && !inQuotes) {
      result.push(current);
      current = '';
    } else {
      current += char;
    }
  }
  result.push(current);
  return result;
}

/** "HH:mm" of a date (local time), the form the backend stores the schedule time in. */
export function formatTime24FromDate(date: Date): string {
  if (!date) return '';
  return date.toTimeString().substring(0, 5);
}

/** Today's date at the given "HH:mm" (used to show a stored schedule time in the time picker). */
export function convertTimeStringToDate(time: string): Date {
  const [h, m] = time.split(':').map(Number);
  const d = new Date();
  d.setHours(h, m, 0, 0);
  return d;
}

const pad2 = (n: number): string => String(n).padStart(2, '0');

/** Reads a Date (or a string the Date constructor understands); null when there is nothing valid to read. */
function readDate(value: unknown): Date | null {
  if (value instanceof Date) return isNaN(value.getTime()) ? null : value;
  if (typeof value === 'string' && value.trim()) {
    const parsed = new Date(value);
    return isNaN(parsed.getTime()) ? null : parsed;
  }
  return null;
}

/** "YYYY-MM-DD" (local) for a native `<input type="date">`; a value already in that form is kept. */
export function toDateInputValue(value: unknown): string {
  if (typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value)) return value;
  const d = readDate(value);
  return d ? `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}` : '';
}

/** The local-midnight Date of a native date input value (what the former date picker produced); null when empty. */
export function fromDateInputValue(value: string | null | undefined): Date | null {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value ?? '');
  return m ? new Date(Number(m[1]), Number(m[2]) - 1, Number(m[3])) : null;
}

/** "YYYY-MM-DDTHH:mm" (local) for a native `<input type="datetime-local">`. */
export function toDateTimeInputValue(value: unknown): string {
  const d = readDate(value);
  return d ? `${toDateInputValue(d)}T${pad2(d.getHours())}:${pad2(d.getMinutes())}` : '';
}

/** The local Date of a native datetime-local value (what the former date-time picker produced); null when empty. */
export function fromDateTimeInputValue(value: string | null | undefined): Date | null {
  const m = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})/.exec(value ?? '');
  return m ? new Date(Number(m[1]), Number(m[2]) - 1, Number(m[3]), Number(m[4]), Number(m[5])) : null;
}

/** "HH:mm" for a native `<input type="time">`; accepts a Date, an "HH:mm" string or an ISO date-time. */
export function toTimeInputValue(value: unknown): string {
  if (typeof value === 'string' && /^\d{2}:\d{2}/.test(value)) return value.substring(0, 5);
  const d = readDate(value);
  return d ? formatTime24FromDate(d) : '';
}

/** Today's Date at a native time input value (what the former time picker produced); null when empty. */
export function fromTimeInputValue(value: string | null | undefined): Date | null {
  return value && /^\d{2}:\d{2}/.test(value) ? convertTimeStringToDate(value.substring(0, 5)) : null;
}

/** A copy of a multi-selection with the value added, or removed when it was already there. */
export function toggleSelection<T>(selection: readonly T[] | null | undefined, value: T): T[] {
  const current = Array.isArray(selection) ? selection : [];
  return current.includes(value) ? current.filter((v) => v !== value) : [...current, value];
}

/**
 * Converts a filter value to the form the backend expects for its type. The original app assumed IST (+05:30) for a
 * DATETIME typed without a time zone; that value is sent to the API, not displayed.
 */
export function transformFilter(filter: SearchFilterRequest): SearchFilterRequest {
  const transformed = { ...filter };
  switch (filter.fieldType) {
    case 'DATETIME':
      if (filter.fieldValue != null) {
        let date: Date | null = null;
        if (filter.fieldValue instanceof Date) {
          date = filter.fieldValue;
        } else if (typeof filter.fieldValue === 'string') {
          const value = filter.fieldValue.trim();
          const hasTimezone = /Z$|[+-]\d{2}:\d{2}$/.test(value);
          const normalized = hasTimezone ? value : `${value}+05:30`;
          const parsed = new Date(normalized);
          if (!isNaN(parsed.getTime())) {
            date = parsed;
          }
        }
        transformed.fieldValue = date ? date.toISOString() : filter.fieldValue;
      }
      break;
    case 'DATE':
      if (filter.fieldValue != null) {
        const value = String(filter.fieldValue).trim();
        const ddmmyyyyRegex = /^(\d{2})-(\d{2})-(\d{4})$/;
        const yyyymmddRegex = /^(\d{4})-(\d{2})-(\d{2})$/;
        if (ddmmyyyyRegex.test(value)) {
          const [, day, month, year] = value.match(ddmmyyyyRegex)!;
          transformed.fieldValue = `${year}-${month}-${day}`;
        } else if (yyyymmddRegex.test(value)) {
          transformed.fieldValue = value;
        } else {
          const d = new Date(value);
          if (!isNaN(d.getTime())) {
            transformed.fieldValue = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
          } else {
            transformed.fieldValue = value;
          }
        }
      }
      break;
    case 'INTEGER':
      transformed.fieldValue = filter.fieldValue ? Number(filter.fieldValue)?.toString() : '';
      break;
    case 'BOOLEAN':
      transformed.fieldValue = (filter.fieldValue === 'true' || filter.fieldValue === '1')?.toString();
      break;
    case 'STRING':
      if (
        filter.dateGroup === true &&
        filter.fieldValue !== null &&
        (typeof filter.fieldValue === 'string' || typeof filter.fieldValue === 'number' || filter.fieldValue instanceof Date)
      ) {
        const dateObj = new Date(filter.fieldValue);
        dateObj.setDate(dateObj.getDate() + 1);
        transformed.fieldValue = dateObj.toISOString().split('T')[0];
      } else {
        transformed.fieldValue = filter.fieldValue != null ? String(filter.fieldValue).trim() : '';
      }
      break;
    default:
      break;
  }
  return transformed;
}

/** Keeps the entries whose key or label contains the (trimmed, case-insensitive) search text. */
export function filterFieldMap(fieldMap: Record<string, string> | undefined, search: string): Record<string, string> {
  const s = (search || '').trim().toLowerCase();
  if (!fieldMap) return {};
  if (!s) return { ...fieldMap };
  return Object.entries(fieldMap)
    .filter(([key, value]) => (value || '').toLowerCase().includes(s) || (key || '').toLowerCase().includes(s))
    .reduce((acc: Record<string, string>, [key, value]) => {
      acc[key] = value;
      return acc;
    }, {});
}

/* ---- Wizard helpers (stepper state, "why is Next disabled", review) ---- */

/** Minimal shape of a form control read by {@link collectControlIssues}. */
export interface RcControlLike {
  invalid: boolean;
  errors: Record<string, unknown> | null;
}

/** Name of a control up to its first `_` (`outputFileName_0` -> `outputFileName`, `amtField_orders` -> `amtField`). */
export function controlBaseName(name: string): string {
  return name.split('_')[0];
}

/**
 * Splits the invalid controls into "missing" (a `required` error) and "invalid" (any other error) and returns the
 * label key of each (looked up by {@link controlBaseName}), without duplicates, in form order. Controls without a
 * label key are counted in `unlabelled`.
 */
export function collectControlIssues(
  controls: Record<string, RcControlLike>,
  labelKeys: Readonly<Record<string, string>>,
): { missing: string[]; invalid: string[]; unlabelled: number } {
  const missing: string[] = [];
  const invalid: string[] = [];
  let unlabelled = 0;
  for (const [name, control] of Object.entries(controls)) {
    if (!control?.invalid) continue;
    const label = labelKeys[controlBaseName(name)];
    if (!label) {
      unlabelled++;
      continue;
    }
    const target = control.errors?.['required'] ? missing : invalid;
    if (!target.includes(label)) target.push(label);
  }
  return { missing, invalid, unlabelled };
}

/** Keys of the steps whose completion flag (same index) is set. */
export function completedStepKeysOf(stepKeys: readonly string[], doneFlags: readonly boolean[]): string[] {
  return stepKeys.filter((_, index) => !!doneFlags[index]);
}

/** Keys of the steps that may not be opened: not enabled by `isEnabled` and not the current one. */
export function lockedStepKeysOf(stepKeys: readonly string[], current: number, isEnabled: (index: number) => boolean): string[] {
  return stepKeys.filter((_, index) => index !== current && !isEnabled(index));
}

/** Returns `previous` when `next` has the same items in the same order (keeps bindings stable between checks). */
export function stableList<T>(previous: T[], next: T[]): T[] {
  return previous.length === next.length && previous.every((v, i) => v === next[i]) ? previous : next;
}

/** A value as the review summary shows it: `fallback` for null, undefined, an empty string or an empty list. */
export function displayValue(value: unknown, fallback: string): string {
  if (value === null || value === undefined || value === '') return fallback;
  if (Array.isArray(value)) return value.length ? value.join(', ') : fallback;
  return String(value);
}

/** The report scope the two flags describe (merchant wins, as the component enforces), or null for neither. */
export function scopeOf(spec: { productSpecific?: boolean; merchantSpecific?: boolean } | null | undefined): 'APPLICATION' | 'MERCHANT' | null {
  if (spec?.merchantSpecific) return 'MERCHANT';
  if (spec?.productSpecific) return 'APPLICATION';
  return null;
}

/** "HH:mm" of a schedule time (a Date from the time input or an "HH:mm[:ss]" string); empty when not set. */
export function scheduleTimeText(value: unknown): string {
  if (value instanceof Date && !Number.isNaN(value.getTime())) {
    return `${String(value.getHours()).padStart(2, '0')}:${String(value.getMinutes()).padStart(2, '0')}`;
  }
  if (typeof value === 'string' && /^\d{1,2}:\d{2}/.test(value)) return value.slice(0, 5);
  return '';
}
