import {
  CommonEnvelope,
  EnvelopeKind,
  FieldError,
  PageView,
  QueryParams,
  UnwrappedError,
  WorkflowEnvelope,
  WrappedRequest,
} from '../models/api-envelopes.models';

/** Pure helpers behind EnvelopeHttpService (kept free of Angular so they are trivial to test). */

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function asString(value: unknown): string | undefined {
  return typeof value === 'string' && value.trim() ? value : undefined;
}

function asFieldErrors(value: unknown): FieldError[] | undefined {
  if (!Array.isArray(value)) return undefined;
  const list = value
    .filter(isRecord)
    .map((v) => ({ field: asString(v['field']) ?? '', message: asString(v['message']) ?? '' }))
    .filter((v) => v.field || v.message);
  return list.length ? list : undefined;
}

/** Wraps a Train/Config write body as `{ requestObject }`; Workflow bodies and absent bodies pass through. */
export function wrapRequest<B>(kind: EnvelopeKind, body: B | undefined, wrap = true): B | WrappedRequest<B> | undefined {
  if (body === undefined || !wrap || kind === 'workflow') return body;
  return { requestObject: body };
}

/** Opens an envelope. Throws {@link UnwrappedError} on `success:false` / `status:false`. */
export function unwrapEnvelope<T>(kind: EnvelopeKind, body: unknown, httpStatus = 200): T {
  if (kind === 'workflow') {
    const env = body as WorkflowEnvelope<T> | null;
    if (isRecord(env) && env['status'] === false) {
      throw { message: asString(env['errorMsg']) ?? '', status: httpStatus } satisfies UnwrappedError;
    }
    return (isRecord(env) ? env['object'] : undefined) as T;
  }
  const env = body as CommonEnvelope<T> | null;
  if (isRecord(env) && env['success'] === false) {
    throw {
      message: asString(env['message']) ?? '',
      errorCode: asString(env['errorCode']),
      status: httpStatus,
      fieldErrors: asFieldErrors(env['responseObject']),
    } satisfies UnwrappedError;
  }
  return (isRecord(env) ? env['responseObject'] : undefined) as T;
}

/**
 * Reshapes whatever was thrown (an HttpErrorResponse with an envelope or Spring error body, an
 * {@link UnwrappedError}, a plain Error) into an {@link UnwrappedError}. `errorBody` is the already-parsed body.
 */
export function toUnwrappedError(status: number, errorBody: unknown, fallbackMessage = ''): UnwrappedError {
  if (isRecord(errorBody)) {
    const message =
      asString(errorBody['message']) ?? asString(errorBody['errorMsg']) ?? asString(errorBody['error']) ?? fallbackMessage;
    return {
      message,
      errorCode: asString(errorBody['errorCode']),
      status,
      fieldErrors: asFieldErrors(errorBody['responseObject']),
    };
  }
  return { message: typeof errorBody === 'string' && errorBody.trim() ? errorBody : fallbackMessage, status };
}

/** Type guard for what EnvelopeHttpService throws. */
export function isUnwrappedError(value: unknown): value is UnwrappedError {
  // HttpErrorResponse also has a numeric status and a string message; it is not ours (it carries headers).
  return isRecord(value) && !(value instanceof Error) && !('headers' in value) && typeof value['status'] === 'number' && typeof value['message'] === 'string';
}

function toNumber(value: unknown, fallback: number): number {
  const n = typeof value === 'number' ? value : Number(value);
  return Number.isFinite(n) ? n : fallback;
}

/**
 * Normalises the three list shapes to a {@link PageView} with a one-based page:
 * - Train custom lists: `{ items, total, page (1-based), pageSize, ...extras }`
 * - Spring `PageResult` (Config, some Train): `{ content, totalElements, number (0-based), size, totalPages }`
 * - Workflow `ChangeRequestPage`: `{ items, page (0-based), size, total }` (total also in X-Total-Count)
 */
export function toPageView<T>(kind: EnvelopeKind, raw: unknown, totalHeader?: number | null): PageView<T> {
  const r = isRecord(raw) ? raw : {};
  const items = (Array.isArray(r['content']) ? r['content'] : Array.isArray(r['items']) ? r['items'] : []) as T[];
  const springShape = Array.isArray(r['content']);
  const total = toNumber(r['totalElements'] ?? r['total'], totalHeader ?? items.length);
  const pageSize = toNumber(r['pageSize'] ?? r['size'], items.length || 1);
  let page: number;
  if (springShape) page = toNumber(r['number'], 0) + 1;
  else if (kind === 'workflow') page = toNumber(r['page'], 0) + 1;
  else page = toNumber(r['page'], 1);
  const totalPages = toNumber(r['totalPages'], Math.max(1, Math.ceil(total / Math.max(pageSize, 1))));
  return { items, total: total || (totalHeader ?? 0), page: Math.max(page, 1), pageSize, totalPages };
}

/**
 * Page number to send for a one-based UI page: Workflow wants zero-based, Train and Config one-based
 * (verified in AdminBookingUseCase / ChangeRequestService).
 */
export function pageParamFor(kind: EnvelopeKind, uiPage: number): number {
  const page = Math.max(1, Math.floor(uiPage) || 1);
  return kind === 'workflow' ? page - 1 : page;
}

/** Drops null/undefined/blank values and stringifies the rest. */
export function cleanParams(params?: QueryParams): Record<string, string> {
  const out: Record<string, string> = {};
  if (!params) return out;
  for (const [key, value] of Object.entries(params)) {
    if (value === null || value === undefined) continue;
    const text = String(value).trim();
    if (text !== '') out[key] = text;
  }
  return out;
}
