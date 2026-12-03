import {
  HtmlPreviewRequest,
  HtmlPreviewResponse,
  HtmlTemplateApiError,
  HtmlTemplateCreateRequest,
  HtmlTemplateFieldError,
  HtmlTemplateRemovedItem,
  HtmlTemplateUpdateRequest,
  HtmlTemplateVariable,
  HtmlTemplateWarning,
} from '../../../shared/html-template.model';
import {
  BYTES_PER_KB,
  HTML_ERROR_INVALID,
  HTML_ERROR_LIMIT,
  HTML_HASH_PREVIEW_LENGTH,
  HTML_INLINE_FIELDS,
  HTML_SECTION_TYPES,
  HTML_TEMPLATE_ERROR_FALLBACK_KEY,
  HTML_TEMPLATE_ERROR_KEYS,
  HTML_TEMPLATE_LIMIT_KEYS,
  HTML_TEMPLATE_STATUS_KEYS,
  HTML_TEMPLATE_TEXT_KEYS,
  HTML_WARNING_UNKNOWN_PLACEHOLDER,
  MUSTACHE,
} from './html-template.constants';

/* ============================== editor text ============================== */

/** True for an empty or whitespace-only text. */
export function isBlank(text: string | null | undefined): boolean {
  return !text || text.trim().length === 0;
}

/** Number of lines of a text (an empty text still has one line). */
export function lineCount(text: string | null | undefined): number {
  return text ? text.split('\n').length : 1;
}

/** The gutter content: line numbers 1..n separated by newlines. */
export function lineNumberText(text: string | null | undefined): string {
  return Array.from({ length: lineCount(text) }, (_unused, index) => String(index + 1)).join('\n');
}

/** Text after an edit and where the caret goes. */
export interface CursorEdit {
  value: string;
  caret: number;
}

/** Replaces the selection [start, end) with `insert` (positions are clamped) and puts the caret after it. */
export function insertAtCursor(value: string, start: number | null | undefined, end: number | null | undefined, insert: string): CursorEdit {
  const length = value.length;
  const from = Math.min(Math.max(start ?? length, 0), length);
  const to = Math.min(Math.max(end ?? from, from), length);
  return { value: value.slice(0, from) + insert + value.slice(to), caret: from + insert.length };
}

/** Size of a text in UTF-8 bytes (what the server's size limit counts). */
export function utf8ByteLength(text: string | null | undefined): number {
  return text ? new TextEncoder().encode(text).length : 0;
}

/** A byte count for people: `512 B`, `12.4 KB`, `1.3 MB` (unit symbols are not translated). */
export function formatBytes(bytes: number | null | undefined): string {
  const value = Math.max(0, bytes ?? 0);
  if (value < BYTES_PER_KB) {
    return `${value} B`;
  }
  if (value < BYTES_PER_KB * BYTES_PER_KB) {
    return `${(value / BYTES_PER_KB).toFixed(1)} KB`;
  }
  return `${(value / BYTES_PER_KB / BYTES_PER_KB).toFixed(1)} MB`;
}

/** Decodes base64 into a Blob of the given type. */
export function base64ToBlob(base64: string, type: string): Blob {
  const binary = atob(base64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return new Blob([bytes], { type });
}

/** First characters of a SHA-256, for display (the full value goes in a title). */
export function shortHash(sha: string | null | undefined): string {
  return sha ? sha.slice(0, HTML_HASH_PREVIEW_LENGTH) : '';
}

/* ============================== placeholders ============================== */

/** How a placeholder is shown in the reference: `{{name}}` (`{{.}}` for the current item). */
export function placeholderLabel(variable: HtmlTemplateVariable): string {
  return MUSTACHE.open + variable.name + MUSTACHE.close;
}

/** What "Insert" adds: a section (`{{#rows}}` ... `{{/rows}}`) for lists and flags, else the placeholder itself. */
export function placeholderSnippet(variable: HtmlTemplateVariable): string {
  if (HTML_SECTION_TYPES.includes(variable.type) && variable.name !== MUSTACHE.current) {
    const open = MUSTACHE.open + MUSTACHE.section + variable.name + MUSTACHE.close;
    const close = MUSTACHE.open + MUSTACHE.end + variable.name + MUSTACHE.close;
    return `${open}\n${close}`;
  }
  return placeholderLabel(variable);
}

/** How a section is written (`{{#rows}}`), used for "available inside" labels. */
export function sectionLabel(section: string): string {
  return MUSTACHE.open + MUSTACHE.section + section + MUSTACHE.close;
}

/* ============================== errors ============================== */

/** What the screen shows for a failed HTML-template call. */
export interface HtmlTemplateErrorView {
  /** Error code of the answer (HTML_TEMPLATE_INVALID, ...), or null when it had none. */
  code: string | null;
  status: number;
  /** Translation key of the sentence to show. */
  messageKey: string;
  /** Params of that key (`allowed` for limits). */
  params: Record<string, string | number>;
  /** The server's own (English) message, shown when the key is the generic fallback. */
  serverMessage: string | null;
  fieldErrors: HtmlTemplateFieldError[];
  removed: HtmlTemplateRemovedItem[];
}

interface ErrorEnvelope {
  message?: string;
  responseObject?: HtmlTemplateApiError | null;
}

function asRecord(value: unknown): Record<string, unknown> | null {
  return value !== null && typeof value === 'object' ? (value as Record<string, unknown>) : null;
}

function errorKeyFor(code: string | null, status: number, limit: string | undefined): string {
  if (code === HTML_ERROR_LIMIT && limit && HTML_TEMPLATE_LIMIT_KEYS[limit]) {
    return HTML_TEMPLATE_LIMIT_KEYS[limit];
  }
  if (code && HTML_TEMPLATE_ERROR_KEYS[code]) {
    return HTML_TEMPLATE_ERROR_KEYS[code];
  }
  return HTML_TEMPLATE_STATUS_KEYS[status] ?? HTML_TEMPLATE_ERROR_FALLBACK_KEY;
}

/**
 * Reads a failed call (an HttpErrorResponse whose body is the reports envelope with an ApiError, or anything else) into
 * what the screen shows: a translation key by code (limits by kind), else by status, else the generic key plus the
 * server's message; field errors and removed constructs of a 400 HTML_TEMPLATE_INVALID.
 */
export function parseHtmlTemplateError(error: unknown): HtmlTemplateErrorView {
  const outer = asRecord(error);
  const status = typeof outer?.['status'] === 'number' ? (outer['status'] as number) : -1;
  const body = asRecord(outer?.['error']) as ErrorEnvelope | null;
  const apiError = asRecord(body?.responseObject) as HtmlTemplateApiError | null;
  const code = typeof apiError?.code === 'string' && apiError.code ? apiError.code : null;
  const details = apiError?.details ?? null;
  const limit = typeof details?.limit === 'string' ? details.limit : undefined;
  const params: Record<string, string | number> = {};
  if (details?.allowed !== undefined && details.allowed !== null) {
    params['allowed'] = details.allowed;
  }
  const serverMessage = apiError?.message || body?.message || (typeof outer?.['errorMessage'] === 'string' ? (outer['errorMessage'] as string) : null);
  return {
    code,
    status,
    messageKey: errorKeyFor(code, status, limit),
    params,
    serverMessage: serverMessage || null,
    fieldErrors: Array.isArray(details?.fieldErrors) ? details.fieldErrors : [],
    removed: Array.isArray(details?.removed) ? details.removed : [],
  };
}

/** An error view for an answer that was delivered but not successful (`success: false`, no object). */
export function unsuccessfulAnswerError(message: string | null | undefined): HtmlTemplateErrorView {
  return {
    code: null,
    status: 200,
    messageKey: HTML_TEMPLATE_ERROR_FALLBACK_KEY,
    params: {},
    serverMessage: message || null,
    fieldErrors: [],
    removed: [],
  };
}

/* ============================== checks ============================== */

/** Findings shown under the preview and what they mean for saving. */
export interface HtmlTemplateIssues {
  /** Constructs the sanitiser removed: a template with any of them cannot be saved. */
  removals: HtmlTemplateWarning[];
  /** Hints (unknown placeholders, parser repairs): saving is allowed. */
  hints: HtmlTemplateWarning[];
  fieldErrors: HtmlTemplateFieldError[];
  /** Names of unknown placeholders, listed above the checks. */
  unknownPlaceholders: string[];
  /** Problems to fix before saving (0: nothing blocks). */
  blocking: number;
}

export const NO_HTML_TEMPLATE_ISSUES: HtmlTemplateIssues = {
  removals: [],
  hints: [],
  fieldErrors: [],
  unknownPlaceholders: [],
  blocking: 0,
};

/** Distinct names of the unknown placeholders among the warnings. */
export function unknownPlaceholderNames(warnings: readonly HtmlTemplateWarning[]): string[] {
  const names = warnings
    .filter((w) => w.code === HTML_WARNING_UNKNOWN_PLACEHOLDER && !!w.detail)
    .map((w) => w.detail as string);
  return [...new Set(names)];
}

/**
 * The findings of the latest outcome: a 400 HTML_TEMPLATE_INVALID (from preview or save) wins over the last rendered
 * preview; a preview that is not saveable blocks with one problem per removal (at least one).
 */
export function collectIssues(result: HtmlPreviewResponse | null, error: HtmlTemplateErrorView | null): HtmlTemplateIssues {
  if (error && error.code === HTML_ERROR_INVALID) {
    const removals: HtmlTemplateWarning[] = error.removed.map((r) => ({ code: r.code, removal: true, message: r.message, detail: r.detail }));
    return {
      removals,
      hints: [],
      fieldErrors: error.fieldErrors,
      unknownPlaceholders: [],
      blocking: Math.max(1, removals.length + error.fieldErrors.length),
    };
  }
  if (!result) {
    return NO_HTML_TEMPLATE_ISSUES;
  }
  const warnings = result.warnings ?? [];
  const removals = warnings.filter((w) => w.removal);
  return {
    removals,
    hints: warnings.filter((w) => !w.removal),
    fieldErrors: [],
    unknownPlaceholders: unknownPlaceholderNames(warnings),
    blocking: result.saveable ? 0 : Math.max(1, removals.length),
  };
}

/** Field errors of one control. */
export function fieldErrorsFor(errors: readonly HtmlTemplateFieldError[], field: string): HtmlTemplateFieldError[] {
  return errors.filter((e) => e.field === field);
}

/** Field errors that have no control of their own (listed with the checks). */
export function otherFieldErrors(errors: readonly HtmlTemplateFieldError[]): HtmlTemplateFieldError[] {
  return errors.filter((e) => !HTML_INLINE_FIELDS.includes(e.field));
}

/* ============================== drafts and requests ============================== */

/** What the author edits on the HTML side of the template form. */
export interface HtmlTemplateDraft {
  productName: string;
  templateName: string;
  description: string;
  htmlBody: string;
  paperSize: string;
  orientation: string;
  /** IANA zone, or '' for "use the report's zone". */
  timeZone: string;
}

/** A comparable fingerprint of a draft (unsaved-changes check). */
export function draftSnapshot(draft: HtmlTemplateDraft): string {
  return JSON.stringify([draft.productName, draft.templateName, draft.description, draft.htmlBody, draft.paperSize, draft.orientation, draft.timeZone]);
}

/** `POST /html/create` request object (an empty time zone is left out). */
export function buildHtmlCreateRequest(draft: HtmlTemplateDraft): HtmlTemplateCreateRequest {
  return {
    productName: draft.productName,
    templateName: draft.templateName,
    description: draft.description,
    htmlBody: draft.htmlBody,
    paperSize: draft.paperSize,
    orientation: draft.orientation,
    ...(draft.timeZone ? { renderTimeZone: draft.timeZone } : {}),
  };
}

/** `POST /html/update` request object: only what the update may change (product and name are fixed). */
export function buildHtmlUpdateRequest(id: string, draft: HtmlTemplateDraft): HtmlTemplateUpdateRequest {
  return {
    id,
    htmlBody: draft.htmlBody,
    paperSize: draft.paperSize,
    orientation: draft.orientation,
    description: draft.description,
    ...(draft.timeZone ? { renderTimeZone: draft.timeZone } : {}),
  };
}

/** `POST /html/preview` request object (no sample data: the service's built-in sample rows are used). */
export function buildHtmlPreviewRequest(draft: HtmlTemplateDraft): HtmlPreviewRequest {
  return {
    htmlBody: draft.htmlBody,
    paperSize: draft.paperSize,
    orientation: draft.orientation,
    ...(draft.productName ? { productName: draft.productName } : {}),
    ...(draft.templateName ? { templateName: draft.templateName } : {}),
    ...(draft.timeZone ? { timeZone: draft.timeZone } : {}),
  };
}

/** Why Save is disabled, as a translation key and its params; null when nothing in the HTML side blocks it. */
export interface SaveBlocker {
  key: string;
  params: Record<string, string | number>;
}

/** The first reason that blocks saving an HTML template: empty body, body over the size limit, open problems. */
export function htmlSaveBlocker(body: string, bytes: number, maxBytes: number | null, issues: HtmlTemplateIssues): SaveBlocker | null {
  if (isBlank(body)) {
    return { key: HTML_TEMPLATE_TEXT_KEYS.emptyBody, params: {} };
  }
  if (maxBytes && bytes > maxBytes) {
    return { key: HTML_TEMPLATE_TEXT_KEYS.tooLarge, params: { max: formatBytes(maxBytes) } };
  }
  if (issues.blocking === 1) {
    return { key: HTML_TEMPLATE_TEXT_KEYS.fixOne, params: { count: 1 } };
  }
  if (issues.blocking > 1) {
    return { key: HTML_TEMPLATE_TEXT_KEYS.fixMany, params: { count: issues.blocking } };
  }
  return null;
}
