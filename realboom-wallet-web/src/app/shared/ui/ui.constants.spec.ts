import { DEFAULT_STATUS_TONE, statusTone } from './ui.constants';

describe('statusTone', () => {
  const map = { PAID: 'success', FAILED: 'danger' } as const;
  it('returns the mapped tone', () => expect(statusTone(map, 'PAID')).toBe('success'));
  it('is neutral for unknown, empty or missing codes', () => {
    expect(DEFAULT_STATUS_TONE).toBe('neutral');
    expect(statusTone(map, 'NEW')).toBe('neutral');
    expect(statusTone(map, '')).toBe('neutral');
    expect(statusTone(map, null)).toBe('neutral');
    expect(statusTone(map, 'constructor')).toBe('neutral');
  });
});
