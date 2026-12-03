import { describe, expect, it } from 'vitest';
import { shortId, userLabel } from './user-label.util';

describe('user-label.util', () => {
  const id = 'b7ddf33d-8312-4e17-9a03-f03274ebe31b';

  it('shows the name and login of a known user', () => {
    expect(userLabel(id, { id, userName: 'asha', displayName: 'Asha Rao', email: null })).toBe('Asha Rao (asha)');
  });

  it('does not repeat the login when it is the name', () => {
    expect(userLabel(id, { id, userName: 'asha', displayName: null, email: null })).toBe('asha');
  });

  it('falls back to a short id, or a dash when there is none', () => {
    expect(userLabel(id)).toBe(shortId(id));
    expect(shortId(id)).toBe('#' + id.slice(-8));
    expect(userLabel(null)).toBe('—');
    expect(shortId('system')).toBe('system');
  });
});
