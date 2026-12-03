import {
  canEscalateTicket,
  isTicketActive,
  normalizedStatus,
  requesterTypeCode,
  toThreadMessages,
} from './support-ticket.helpers';

describe('support-ticket helpers', () => {
  it('orders messages oldest first and keeps undated ones last in stored order', () => {
    const out = toThreadMessages([
      { id: 'b', messageText: 'two', sentAt: '2026-10-01T10:02:00Z' },
      { id: 'x', messageText: 'undated 1' },
      { id: 'a', messageText: 'one', sentAt: '2026-10-01T10:00:00Z' },
      { id: 'y', messageText: 'undated 2', sentAt: 'not a date' },
    ]);
    expect(out.map((m) => m.id)).toEqual(['a', 'b', 'x', 'y']);
  });

  it('takes the side from sender, else from the sender type, and reads the old snake_case shape', () => {
    const [explicit, staff, legacyUser, legacyAgent] = toThreadMessages([
      { sender: 'requester', senderType: 'ADMIN', messageText: 'a', sentAt: '2026-10-01T10:00:00Z' },
      { senderType: 'ADMIN', messageText: 'b', sentAt: '2026-10-01T10:01:00Z' },
      { sender_type: 'user', message_text: 'c', created_at: '2026-10-01T10:02:00Z' },
      { sender_type: 'agent', message_text: 'd', created_at: '2026-10-01T10:03:00Z' },
    ]);
    expect(explicit.side).toBe('REQUESTER');
    expect(staff.side).toBe('SUPPORT');
    expect(legacyUser).toMatchObject({ side: 'REQUESTER', text: 'c', senderType: 'user', sentAt: '2026-10-01T10:02:00Z' });
    expect(legacyAgent.side).toBe('SUPPORT');
    expect(staff.id).toBe('message-1');
    expect(staff.internal).toBe(false);
  });

  it('returns an empty thread for missing data and fills gaps', () => {
    expect(toThreadMessages(null)).toEqual([]);
    expect(toThreadMessages(undefined)).toEqual([]);
    const [m] = toThreadMessages([{ internal: true }]);
    expect(m).toMatchObject({ text: '', senderName: null, sentAt: null, internal: true, side: 'REQUESTER' });
  });

  it('derives status rules', () => {
    expect(normalizedStatus({ status: 'IN_PROGRESS' })).toBe('in_progress');
    expect(normalizedStatus(null)).toBe('');
    expect(isTicketActive({ status: 'OPEN' })).toBe(true);
    expect(isTicketActive({ status: 'ESCALATED' })).toBe(true);
    expect(isTicketActive({ status: 'CLOSED' })).toBe(false);
    expect(isTicketActive({})).toBe(false);
    expect(canEscalateTicket({ status: 'PENDING_USER' })).toBe(true);
    expect(canEscalateTicket({ status: 'ESCALATED' })).toBe(false);
  });

  it('maps a missing requester type to STAFF', () => {
    expect(requesterTypeCode({ requesterType: 'driver' })).toBe('DRIVER');
    expect(requesterTypeCode({ requesterType: null })).toBe('STAFF');
    expect(requesterTypeCode(undefined)).toBe('STAFF');
  });
});
