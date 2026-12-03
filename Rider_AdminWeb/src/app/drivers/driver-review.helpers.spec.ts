import { describe, expect, it } from 'vitest';
import { allowedDecisions, displayAnswer, formatBytes, humaniseField } from './driver-review.helpers';

describe('driver review helpers', () => {
  it('turns a field key into words', () => {
    expect(humaniseField('fullName')).toBe('Full name');
    expect(humaniseField('vehicle_registration-number')).toBe('Vehicle registration number');
    expect(humaniseField('pan2Card')).toBe('Pan2 card');
    expect(humaniseField('')).toBe('');
  });

  it('shows an answer as text, a list joined, an object as JSON and nothing as a dash', () => {
    expect(displayAnswer('Asha')).toBe('Asha');
    expect(displayAnswer(42)).toBe('42');
    expect(displayAnswer(false)).toBe('false');
    expect(displayAnswer(['a', 'b'])).toBe('a, b');
    expect(displayAnswer([])).toBe('—');
    expect(displayAnswer({ city: 'BLR' })).toBe('{"city":"BLR"}');
    expect(displayAnswer(null)).toBe('—');
    expect(displayAnswer(undefined)).toBe('—');
    expect(displayAnswer('')).toBe('—');
  });

  it('formats a file size and a dash when it is unknown', () => {
    expect(formatBytes(980)).toBe('980 B');
    expect(formatBytes(12_595)).toBe('12.3 KB');
    expect(formatBytes(4.1 * 1024 * 1024)).toBe('4.1 MB');
    expect(formatBytes(null)).toBe('—');
    expect(formatBytes(undefined)).toBe('—');
    expect(formatBytes(-1)).toBe('—');
  });

  it('offers on an open review approve, return and reject, each only with its own privilege', () => {
    const all = () => true;
    expect(allowedDecisions(true, all)).toEqual(['APPROVED', 'RETURNED', 'REJECTED']);
    expect(allowedDecisions(true, (p) => p === 'ONBOARDING_ADMIN_REVIEW_APPROVE')).toEqual(['APPROVED']);
    expect(allowedDecisions(true, (p) => p === 'ADMIN_DRIVER_APPROVE')).toEqual([]);
  });

  it('offers on a driver account without a review only approve and reject, with the driver privileges', () => {
    expect(allowedDecisions(false, () => true)).toEqual(['APPROVED', 'REJECTED']);
    expect(allowedDecisions(false, (p) => p === 'ADMIN_DRIVER_REJECT')).toEqual(['REJECTED']);
    expect(allowedDecisions(false, (p) => p === 'ONBOARDING_ADMIN_REVIEW_APPROVE')).toEqual([]);
  });
});
