import { describe, expect, it } from 'vitest';
import { calendarDaysAgo, startsGroup, startsNewDay } from './messages.helpers';
import { Message } from './messages.models';

function msg(id: string, sender: string, sentAt: string): Message {
  return { id, conversationId: 'c1', senderProfileId: sender, content: id, sentAt, deleted: false };
}

describe('messages.helpers (thread layout)', () => {
  const now = new Date(2026, 9, 17, 14, 0, 0); // 17 Oct 2026, local time

  it('counts calendar days, not 24-hour spans', () => {
    expect(calendarDaysAgo(new Date(2026, 9, 17, 0, 5).toISOString(), now)).toBe(0);
    expect(calendarDaysAgo(new Date(2026, 9, 16, 23, 55).toISOString(), now)).toBe(1);
    expect(calendarDaysAgo(new Date(2026, 9, 10, 9, 0).toISOString(), now)).toBe(7);
  });

  it('puts a day separator above the first message and at each new day', () => {
    const list = [
      msg('a', 'me', new Date(2026, 9, 16, 22, 0).toISOString()),
      msg('b', 'me', new Date(2026, 9, 16, 22, 1).toISOString()),
      msg('c', 'me', new Date(2026, 9, 17, 8, 0).toISOString()),
    ];
    expect(startsNewDay(list, 0)).toBe(true);
    expect(startsNewDay(list, 1)).toBe(false);
    expect(startsNewDay(list, 2)).toBe(true);
  });

  it('groups consecutive messages of one sender, and splits on sender, day and long pauses', () => {
    const t = (h: number, m: number) => new Date(2026, 9, 17, h, m).toISOString();
    const list = [
      msg('a', 'me', t(9, 0)),
      msg('b', 'me', t(9, 2)), // same sender, 2 minutes later: same run
      msg('c', 'them', t(9, 3)), // other sender: new run
      msg('d', 'them', t(9, 30)), // same sender but a 27-minute pause: new run
    ];
    expect([0, 1, 2, 3].map((i) => startsGroup(list, i))).toEqual([true, false, true, true]);
  });
});
