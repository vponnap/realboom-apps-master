import { describe, expect, it } from 'vitest';

import { decodeJwtPayload } from './jwt';

function token(payload: unknown): string {
  const b64 = btoa(JSON.stringify(payload)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  return `h.${b64}.s`;
}

describe('decodeJwtPayload', () => {
  it('decodes the claims of a well-formed token', () => {
    expect(decodeJwtPayload(token({ sub: 'u1', email: 'a@b.c', roles: ['OPS'] }))).toEqual({
      sub: 'u1',
      email: 'a@b.c',
      roles: ['OPS'],
    });
  });

  it('handles base64url padding and url-safe characters', () => {
    const claims = { sub: 'user?>>', email: 'x', roles: [] as string[] };
    expect(decodeJwtPayload(token(claims))).toEqual(claims);
  });

  it('returns null when the token does not have three parts', () => {
    expect(decodeJwtPayload('only.two')).toBeNull();
  });

  it('returns null when the payload is not decodable JSON', () => {
    expect(decodeJwtPayload('h.!!!!.s')).toBeNull();
    expect(decodeJwtPayload(`h.${btoa('not json')}.s`)).toBeNull();
  });
});
