import { hostUserEmail } from './host-user.util';

describe('hostUserEmail', () => {
  afterEach(() => localStorage.removeItem('user_data'));

  it('reads the e-mail Rider_Web stored', () => {
    localStorage.setItem('user_data', JSON.stringify({ id: '1', email: 'a@b.c' }));
    expect(hostUserEmail()).toBe('a@b.c');
  });

  it('is empty when nothing, no e-mail or unreadable data is stored', () => {
    expect(hostUserEmail()).toBe('');
    localStorage.setItem('user_data', JSON.stringify({ id: '1' }));
    expect(hostUserEmail()).toBe('');
    localStorage.setItem('user_data', '{not json');
    expect(hostUserEmail()).toBe('');
  });
});
