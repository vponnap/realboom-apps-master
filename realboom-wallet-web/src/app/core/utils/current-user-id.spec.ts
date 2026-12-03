import { vi } from 'vitest';
import { USER_DATA_STORAGE_KEY } from '../constants/auth.constants';
import { currentUserId } from './current-user-id';

describe('currentUserId', () => {
  afterEach(() => {
    localStorage.clear();
    vi.restoreAllMocks();
  });

  it('reads the id of the stored user', () => {
    localStorage.setItem(USER_DATA_STORAGE_KEY, JSON.stringify({ id: 'u1' }));
    expect(currentUserId()).toBe('u1');
  });
  it('is null when nobody is stored or the user has no id', () => {
    expect(currentUserId()).toBeNull();
    localStorage.setItem(USER_DATA_STORAGE_KEY, JSON.stringify({ name: 'x' }));
    expect(currentUserId()).toBeNull();
  });
  it('is null for corrupt storage', () => {
    localStorage.setItem(USER_DATA_STORAGE_KEY, '{oops');
    expect(currentUserId()).toBeNull();
  });
});
