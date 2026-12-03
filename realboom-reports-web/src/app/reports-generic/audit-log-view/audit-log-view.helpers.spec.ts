import { decodeBase64Body, stringifyHeaders } from './audit-log-view.helpers';

describe('decodeBase64Body', () => {
  it('gives null for empty input', () => {
    expect(decodeBase64Body('')).toBeNull();
    expect(decodeBase64Body(null)).toBeNull();
    expect(decodeBase64Body(undefined)).toBeNull();
  });

  it('decodes base64 text', () => {
    expect(decodeBase64Body(window.btoa('{"a":1}'))).toBe('{"a":1}');
  });

  it('decodes percent-encoded UTF-8 inside the base64', () => {
    expect(decodeBase64Body(window.btoa(encodeURIComponent('नमस्ते')))).toBe('नमस्ते');
  });
});

describe('stringifyHeaders', () => {
  it('serialises a header map', () => {
    expect(stringifyHeaders({ a: ['1'], b: '2' })).toBe('{"a":["1"],"b":"2"}');
  });
});
