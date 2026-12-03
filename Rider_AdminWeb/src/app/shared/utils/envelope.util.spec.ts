import { cleanParams, isUnwrappedError, pageParamFor, toPageView, toUnwrappedError, unwrapEnvelope, wrapRequest } from './envelope.util';
import { filenameFromContentDisposition } from './download.util';
import { UnwrappedError } from '../models/api-envelopes.models';

function thrownBy(fn: () => unknown): UnwrappedError {
  try {
    fn();
  } catch (e) {
    return e as UnwrappedError;
  }
  throw new Error('expected the call to throw');
}

describe('unwrapEnvelope', () => {
  it('returns responseObject for a successful train/config envelope', () => {
    expect(unwrapEnvelope('train', { success: true, message: 'Success', responseObject: { id: 7 } })).toEqual({ id: 7 });
    expect(unwrapEnvelope('config', { success: true, responseObject: [1, 2] })).toEqual([1, 2]);
  });

  it('throws on success:false answered with HTTP 200 and keeps message and errorCode', () => {
    const err = thrownBy(() => unwrapEnvelope('train', { success: false, message: 'Booking already refunded', errorCode: 'ALREADY_REFUNDED' }));
    expect(err).toEqual({ message: 'Booking already refunded', errorCode: 'ALREADY_REFUNDED', status: 200, fieldErrors: undefined });
  });

  it('extracts field errors from a VALIDATION_ERROR envelope', () => {
    const err = thrownBy(() =>
      unwrapEnvelope('config', {
        success: false,
        message: 'Validation failed',
        errorCode: 'VALIDATION_ERROR',
        responseObject: [{ field: 'name', message: 'must not be blank' }, { nonsense: true }],
      }),
    );
    expect(err.fieldErrors).toEqual([{ field: 'name', message: 'must not be blank' }]);
  });

  it('opens the workflow envelope and throws on status:false', () => {
    expect(unwrapEnvelope('workflow', { status: true, object: { id: 'a' } })).toEqual({ id: 'a' });
    const err = thrownBy(() => unwrapEnvelope('workflow', { status: false, errorMsg: 'Not allowed' }, 409));
    expect(err).toEqual({ message: 'Not allowed', status: 409 });
  });

  it('returns undefined (never throws) for a success envelope without payload or an empty body', () => {
    expect(unwrapEnvelope('train', { success: true })).toBeUndefined();
    expect(unwrapEnvelope('workflow', null)).toBeUndefined();
  });
});

describe('wrapRequest', () => {
  it('wraps train/config bodies as requestObject, leaves workflow and absent bodies alone', () => {
    expect(wrapRequest('train', { a: 1 })).toEqual({ requestObject: { a: 1 } });
    expect(wrapRequest('config', { a: 1 })).toEqual({ requestObject: { a: 1 } });
    expect(wrapRequest('workflow', { a: 1 })).toEqual({ a: 1 });
    expect(wrapRequest('train', undefined)).toBeUndefined();
    expect(wrapRequest('train', { a: 1 }, false)).toEqual({ a: 1 });
  });
});

describe('toUnwrappedError', () => {
  it('reads envelope, spring and workflow error bodies', () => {
    expect(toUnwrappedError(404, { success: false, message: 'Not found', errorCode: 'X' })).toMatchObject({ status: 404, message: 'Not found', errorCode: 'X' });
    expect(toUnwrappedError(500, { status: false, errorMsg: 'Boom' })).toMatchObject({ status: 500, message: 'Boom' });
    expect(toUnwrappedError(400, { error: 'Bad Request' })).toMatchObject({ message: 'Bad Request' });
  });

  it('handles empty, string and non-object bodies', () => {
    expect(toUnwrappedError(0, null)).toEqual({ message: '', status: 0 });
    expect(toUnwrappedError(502, 'Bad gateway')).toEqual({ message: 'Bad gateway', status: 502 });
  });

  it('isUnwrappedError recognises its own shape only', () => {
    expect(isUnwrappedError({ message: '', status: 0 })).toBe(true);
    expect(isUnwrappedError(new Error('x'))).toBe(false);
    expect(isUnwrappedError(null)).toBe(false);
  });
});

describe('toPageView', () => {
  it('normalises the train list shape (one-based page)', () => {
    const view = toPageView<number>('train', { items: [1, 2], total: 41, page: 3, pageSize: 20, statusCounts: {} });
    expect(view).toEqual({ items: [1, 2], total: 41, page: 3, pageSize: 20, totalPages: 3 });
  });

  it('normalises the Spring PageResult shape (zero-based number)', () => {
    const view = toPageView<string>('config', { content: ['a'], totalElements: 11, totalPages: 2, size: 10, number: 1 });
    expect(view).toEqual({ items: ['a'], total: 11, page: 2, pageSize: 10, totalPages: 2 });
  });

  it('normalises the workflow page (zero-based page) and falls back to the X-Total-Count header', () => {
    expect(toPageView<string>('workflow', { items: ['a'], page: 0, size: 20, total: 1 })).toMatchObject({ page: 1, total: 1, pageSize: 20 });
    expect(toPageView<string>('workflow', { items: ['a'], page: 2, size: 20 }, 55)).toMatchObject({ page: 3, total: 55 });
  });

  it('copes with a missing payload', () => {
    expect(toPageView('train', undefined)).toMatchObject({ items: [], total: 0, page: 1 });
  });
});

describe('pageParamFor / cleanParams', () => {
  it('sends zero-based pages to workflow and one-based to train/config', () => {
    expect(pageParamFor('workflow', 1)).toBe(0);
    expect(pageParamFor('workflow', 3)).toBe(2);
    expect(pageParamFor('train', 3)).toBe(3);
    expect(pageParamFor('config', 0)).toBe(1);
  });

  it('drops null, undefined and blank query values', () => {
    expect(cleanParams({ a: 1, b: '  ', c: null, d: undefined, e: false, f: ' x ' })).toEqual({ a: '1', e: 'false', f: 'x' });
  });
});

describe('filenameFromContentDisposition', () => {
  it('reads quoted, bare and RFC 5987 filenames and strips path separators', () => {
    expect(filenameFromContentDisposition('attachment; filename="bookings-2026-10-06.csv"')).toBe('bookings-2026-10-06.csv');
    expect(filenameFromContentDisposition('attachment; filename=report.csv')).toBe('report.csv');
    expect(filenameFromContentDisposition("attachment; filename*=UTF-8''r%C3%A9sum%C3%A9.csv")).toBe('résumé.csv');
    expect(filenameFromContentDisposition('attachment; filename="../../etc/passwd"')).toBe('.._.._etc_passwd');
  });

  it('returns null when absent', () => {
    expect(filenameFromContentDisposition(null)).toBeNull();
    expect(filenameFromContentDisposition('inline')).toBeNull();
  });
});
