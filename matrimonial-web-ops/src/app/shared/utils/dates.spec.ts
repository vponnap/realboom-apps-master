import { describe, expect, it } from 'vitest';

import { ageFromDateOfBirth } from './dates';

describe('ageFromDateOfBirth', () => {
  const now = new Date('2026-06-01T00:00:00Z').getTime();

  it('returns whole years completed', () => {
    expect(ageFromDateOfBirth('1996-01-01', now)).toBe(30);
    expect(ageFromDateOfBirth('1996-12-31', now)).toBe(29);
  });

  it('uses the current time by default', () => {
    expect(ageFromDateOfBirth(new Date(Date.now() - 40.5 * 365.25 * 86_400_000).toISOString())).toBe(40);
  });
});
