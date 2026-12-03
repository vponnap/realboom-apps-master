import { vi } from 'vitest';
import { IdempotencyKeyHolder, newIdempotencyKey } from './wallet-idempotency';

describe('IdempotencyKeyHolder', () => {
  it('reuses the key while the same request is retried', () => {
    const holder = new IdempotencyKeyHolder();
    const first = holder.keyFor({ a: 1 });
    expect(holder.keyFor({ a: 1 })).toBe(first);
  });
  it('issues a new key when the request changes or after a reset', () => {
    const holder = new IdempotencyKeyHolder();
    const first = holder.keyFor({ a: 1 });
    const second = holder.keyFor({ a: 2 });
    expect(second).not.toBe(first);
    holder.reset();
    expect(holder.keyFor({ a: 2 })).not.toBe(second);
  });
});

describe('newIdempotencyKey', () => {
  const UUID_V4 = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;
  afterEach(() => vi.unstubAllGlobals());

  it('uses crypto.randomUUID when available', () => {
    vi.stubGlobal('crypto', { randomUUID: () => 'fixed-uuid' });
    expect(newIdempotencyKey()).toBe('fixed-uuid');
  });
  it('builds a v4 UUID from getRandomValues otherwise', () => {
    vi.stubGlobal('crypto', { getRandomValues: (b: Uint8Array) => b.fill(255) });
    expect(newIdempotencyKey()).toMatch(UUID_V4);
  });
  it('builds a v4 UUID from Math.random when there is no crypto at all', () => {
    vi.stubGlobal('crypto', undefined);
    expect(newIdempotencyKey()).toMatch(UUID_V4);
  });
});
