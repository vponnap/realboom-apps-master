import { removeEmptyValues } from './request-cleaner.util';

describe('removeEmptyValues', () => {
  it('drops empty strings, nulls, empty arrays and empty objects exactly as the original interceptor did', () => {
    const body = {
      a: '',
      b: null,
      c: [],
      d: {},
      e: { f: '', g: [], h: { i: null } },
      keep: 'x',
      list: [1, '', null],
    };
    // The original replacer runs top-down: `e` is not empty when visited, so it stays (here as `{ h: {} }`) after its children are
    // dropped; a dropped array element is serialised as `null`. Both are the behaviour of the source interceptor.
    expect(removeEmptyValues(body)).toEqual({ e: { h: {} }, keep: 'x', list: [1, null, null] });
  });

  it('keeps zero, false and non-empty values', () => {
    expect(removeEmptyValues({ n: 0, ok: false, s: ' ', o: { k: 1 } })).toEqual({ n: 0, ok: false, s: ' ', o: { k: 1 } });
  });

  it('returns FormData untouched', () => {
    const form = new FormData();
    expect(removeEmptyValues(form)).toBe(form);
  });

  it('returns null and undefined as they are', () => {
    expect(removeEmptyValues(null)).toBeNull();
    expect(removeEmptyValues(undefined)).toBeUndefined();
  });
});
