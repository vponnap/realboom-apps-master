import {
  SUPPORT_ESCALATABLE_STATUSES,
  SUPPORT_FINISHED_STATUSES,
  SUPPORT_REQUESTER_STAFF,
  SUPPORT_STAFF_SENDER_TYPES,
} from './support.constants';

/** Side of the conversation a message belongs to (AdminAPI `MessageSender`). */
export type SupportThreadSide = 'REQUESTER' | 'SUPPORT';

/**
 * One message as the AdminAPI stores it (`TicketMessage`, camelCase). The snake_case fields are the older shape the
 * screen used before; both are read so old data still shows.
 */
export interface SupportApiMessage {
  id?: string | null;
  sender?: string | null;
  senderId?: string | null;
  senderType?: string | null;
  senderName?: string | null;
  messageText?: string | null;
  internal?: boolean | null;
  sentAt?: string | null;
  sender_type?: string | null;
  message_text?: string | null;
  created_at?: string | null;
}

/** A message ready for the thread view. */
export interface SupportThreadMessage {
  id: string;
  side: SupportThreadSide;
  senderName: string | null;
  /** Lower-cased sender type ('admin', 'user', 'driver' ...) or '' when unknown. */
  senderType: string;
  text: string;
  internal: boolean;
  sentAt: string | null;
}

/** Fields of a ticket the helpers look at (kept narrow so they work on any ticket shape). */
export interface SupportTicketLike {
  status?: string | null;
  requesterType?: string | null;
}

function sideOf(message: SupportApiMessage, senderType: string): SupportThreadSide {
  const sender = (message.sender ?? '').toUpperCase();
  if (sender === 'SUPPORT' || sender === 'REQUESTER') return sender;
  return SUPPORT_STAFF_SENDER_TYPES.includes(senderType) ? 'SUPPORT' : 'REQUESTER';
}

function timeOf(message: SupportThreadMessage): number {
  const t = message.sentAt ? Date.parse(message.sentAt) : NaN;
  return Number.isNaN(t) ? Number.POSITIVE_INFINITY : t;
}

/**
 * Normalises the AdminAPI thread into view messages, oldest first so the newest is at the bottom. Messages without a
 * usable time keep their stored order after the dated ones.
 */
export function toThreadMessages(raw: readonly SupportApiMessage[] | null | undefined): SupportThreadMessage[] {
  const messages = (raw ?? []).map((m, index): SupportThreadMessage => {
    const senderType = (m.senderType ?? m.sender_type ?? '').toLowerCase();
    return {
      id: m.id || `message-${index}`,
      side: sideOf(m, senderType),
      senderName: m.senderName || null,
      senderType,
      text: m.messageText ?? m.message_text ?? '',
      internal: m.internal === true,
      sentAt: m.sentAt ?? m.created_at ?? null,
    };
  });
  return messages
    .map((message, index) => ({ message, index }))
    .sort((a, b) => timeOf(a.message) - timeOf(b.message) || a.index - b.index)
    .map((entry) => entry.message);
}

/** Lower-cased status code ('' when missing). */
export function normalizedStatus(ticket: SupportTicketLike | null | undefined): string {
  return (ticket?.status ?? '').toLowerCase();
}

/** True while staff can still reply to or resolve the ticket. */
export function isTicketActive(ticket: SupportTicketLike | null | undefined): boolean {
  const status = normalizedStatus(ticket);
  return !!status && !SUPPORT_FINISHED_STATUSES.includes(status);
}

/** True when the ticket may be escalated (not already escalated and not finished). */
export function canEscalateTicket(ticket: SupportTicketLike | null | undefined): boolean {
  return SUPPORT_ESCALATABLE_STATUSES.includes(normalizedStatus(ticket));
}

/** Requester type code of the ticket: CUSTOMER / DRIVER for app tickets, STAFF for tickets staff opened. */
export function requesterTypeCode(ticket: SupportTicketLike | null | undefined): string {
  const type = (ticket?.requesterType ?? '').toUpperCase();
  return type || SUPPORT_REQUESTER_STAFF;
}
