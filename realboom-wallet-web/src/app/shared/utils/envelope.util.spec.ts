import { cleanParams, isUnwrappedError, pageParamFor, toPageView, toUnwrappedError, unwrapEnvelope, wrapRequest } from './envelope.util';

describe('wrapRequest', () => {
  it('wraps a common body', () => expect(wrapRequest('train', { a: 1 })).toEqual({ requestObject: { a: 1 } }));
  it('passes workflow, absent and unwrapped bodies through', () => {
    expect(wrapRequest('workflow', { a: 1 })).toEqual({ a: 1 });
    expect(wrapRequest('train', undefined)).toBeUndefined();
    expect(wrapRequest('train', { a: 1 }, false)).toEqual({ a: 1 });
  });
});

describe('unwrapEnvelope', () => {
  it('opens a successful common envelope', () => expect(unwrapEnvelope('train', { success: true, responseObject: 5 })).toBe(5));
  it('returns undefined for a body that is not an envelope', () => expect(unwrapEnvelope('train', null)).toBeUndefined());

  it('throws the message, code, status and field errors of a failed common envelope', () => {
    try {
      unwrapEnvelope('train', {
        success: false, message: 'bad', errorCode: 'E1',
        responseObject: [{ field: 'f', message: 'm' }, { field: '', message: '' }, 'junk'],
      }, 422);
      expect.unreachable();
    } catch (e) {
      expect(e).toEqual({ message: 'bad', errorCode: 'E1', status: 422, fieldErrors: [{ field: 'f', message: 'm' }] });
    }
  });

  it('opens a workflow envelope and throws on status:false', () => {
    expect(unwrapEnvelope('workflow', { status: true, object: 'x' })).toBe('x');
    expect(unwrapEnvelope('workflow', 'junk')).toBeUndefined();
    expect(() => unwrapEnvelope('workflow', { status: false, errorMsg: 'nope' }, 409)).toThrow();
    try {
      unwrapEnvelope('workflow', { status: false }, 409);
    } catch (e) {
      expect(e).toEqual({ message: '', status: 409 });
    }
  });

  it('leaves field errors undefined when the response object is not a list', () => {
    try {
      unwrapEnvelope('train', { success: false, responseObject: {} });
    } catch (e) {
      expect((e as { fieldErrors?: unknown }).fieldErrors).toBeUndefined();
    }
  });
});

describe('toUnwrappedError', () => {
  it('reads message, errorMsg or error from an object body', () => {
    expect(toUnwrappedError(400, { message: 'm' }).message).toBe('m');
    expect(toUnwrappedError(400, { errorMsg: 'e' }).message).toBe('e');
    expect(toUnwrappedError(500, { error: 'Internal' }).message).toBe('Internal');
    expect(toUnwrappedError(500, { foo: 1 }, 'fallback').message).toBe('fallback');
  });
  it('carries code and field errors', () => {
    const e = toUnwrappedError(400, { message: 'm', errorCode: 'C', responseObject: [{ field: 'a', message: 'b' }] });
    expect(e).toEqual({ message: 'm', errorCode: 'C', status: 400, fieldErrors: [{ field: 'a', message: 'b' }] });
  });
  it('uses a text body, or the fallback for a blank or missing one', () => {
    expect(toUnwrappedError(502, 'Bad gateway')).toEqual({ message: 'Bad gateway', status: 502 });
    expect(toUnwrappedError(502, '  ', 'fb')).toEqual({ message: 'fb', status: 502 });
    expect(toUnwrappedError(0, null)).toEqual({ message: '', status: 0 });
  });
});

describe('isUnwrappedError', () => {
  it('recognises our error shape only', () => {
    expect(isUnwrappedError({ status: 400, message: 'x' })).toBe(true);
    expect(isUnwrappedError(new Error('x'))).toBe(false);
    expect(isUnwrappedError({ status: 400, message: 'x', headers: {} })).toBe(false);
    expect(isUnwrappedError({ status: '400', message: 'x' })).toBe(false);
    expect(isUnwrappedError(null)).toBe(false);
    expect(isUnwrappedError([])).toBe(false);
  });
});

describe('toPageView', () => {
  it('reads a Train list (one-based page)', () => {
    expect(toPageView('train', { items: [1, 2], total: 7, page: 2, pageSize: 2 })).toEqual({ items: [1, 2], total: 7, page: 2, pageSize: 2, totalPages: 4 });
  });
  it('reads a Spring page (zero-based number)', () => {
    expect(toPageView('train', { content: [1], totalElements: 30, number: 1, size: 10, totalPages: 3 })).toEqual({ items: [1], total: 30, page: 2, pageSize: 10, totalPages: 3 });
  });
  it('reads a workflow page (zero-based page) and falls back to the total header', () => {
    expect(toPageView('workflow', { items: [1], page: 0, size: 5 }, 12)).toEqual({ items: [1], total: 12, page: 1, pageSize: 5, totalPages: 3 });
  });
  it('copes with a missing or malformed body', () => {
    expect(toPageView('train', null)).toEqual({ items: [], total: 0, page: 1, pageSize: 1, totalPages: 1 });
    expect(toPageView('train', { items: [1], total: 'x', page: 'y' })).toMatchObject({ total: 1, page: 1 });
    expect(toPageView('train', { items: [], page: -4 }).page).toBe(1);
  });
});

describe('pageParamFor', () => {
  it('is zero-based for workflow and one-based otherwise, never below the first page', () => {
    expect(pageParamFor('workflow', 3)).toBe(2);
    expect(pageParamFor('train', 3)).toBe(3);
    expect(pageParamFor('train', 0)).toBe(1);
    expect(pageParamFor('workflow', Number.NaN)).toBe(0);
    expect(pageParamFor('train', 2.9)).toBe(2);
  });
});

describe('cleanParams', () => {
  it('drops null, undefined and blank values and stringifies the rest', () => {
    expect(cleanParams({ a: ' x ', b: null, c: undefined, d: '  ', e: 0, f: false })).toEqual({ a: 'x', e: '0', f: 'false' });
    expect(cleanParams()).toEqual({});
  });
});
