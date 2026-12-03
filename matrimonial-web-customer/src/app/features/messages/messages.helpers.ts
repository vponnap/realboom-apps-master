import { REACTION_EFFECT_DEFAULT, REACTION_EFFECTS } from './messages.constants';
import { Message, ReactionChip } from './messages.models';

/** Oldest first, by the time sent (then id, so equal times keep a stable order). */
export function sortByTime(messages: readonly Message[]): Message[] {
  return [...messages].sort((a, b) => a.sentAt.localeCompare(b.sentAt) || a.id.localeCompare(b.id));
}

/** Adds fresh messages to the ones shown: a message already shown is replaced by the fresh copy (it may have been read or deleted). */
export function mergeMessages(shown: readonly Message[], fresh: readonly Message[]): Message[] {
  const byId = new Map(shown.map((m) => [m.id, m]));
  for (const message of fresh) byId.set(message.id, message);
  return sortByTime([...byId.values()]);
}

/** Messages from the other member that this member has not read yet. */
export function unreadFromOther(messages: readonly Message[], ownProfileId: string): Message[] {
  return messages.filter((m) => m.senderProfileId !== ownProfileId && !m.readAt && !m.deleted);
}

/** Whole calendar days between a time and now: 0 = today, 1 = yesterday. */
export function calendarDaysAgo(iso: string, now: Date = new Date()): number {
  const then = new Date(iso);
  const a = Date.UTC(then.getFullYear(), then.getMonth(), then.getDate());
  const b = Date.UTC(now.getFullYear(), now.getMonth(), now.getDate());
  return Math.round((b - a) / 86_400_000);
}

/** True when the message at `index` is the first of its calendar day, i.e. a day separator goes above it. */
export function startsNewDay(messages: readonly Message[], index: number): boolean {
  if (index === 0) return true;
  return calendarDaysAgo(messages[index].sentAt, new Date(messages[index - 1].sentAt)) !== 0;
}

/** Longest gap between two messages of one sender that still count as one run (one tail, tight spacing). */
export const GROUP_GAP_MS = 5 * 60 * 1000;

/** True when the message at `index` begins a run: the first, a new sender, a new day, or after a long pause. */
export function startsGroup(messages: readonly Message[], index: number): boolean {
  if (index === 0) return true;
  const previous = messages[index - 1];
  const current = messages[index];
  if (previous.senderProfileId !== current.senderProfileId) return true;
  if (startsNewDay(messages, index)) return true;
  return new Date(current.sentAt).getTime() - new Date(previous.sentAt).getTime() > GROUP_GAP_MS;
}

/** "1.2 MB" style size for an attachment. */
export function formatSize(bytes: number | null | undefined): string {
  if (bytes === null || bytes === undefined || bytes < 0) return '';
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(0)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

/** The emoji the signed-in member reacted to the message with, or null. */
export function myReaction(message: Message, ownProfileId: string): string | null {
  return (message.senderProfileId === ownProfileId ? message.senderReaction : message.recipientReaction) ?? null;
}

/** The message with the signed-in member's reaction set (or cleared with null); the other member's reaction is left as it is. */
export function withReaction(message: Message, ownProfileId: string, emoji: string | null): Message {
  return message.senderProfileId === ownProfileId
    ? { ...message, senderReaction: emoji }
    : { ...message, recipientReaction: emoji };
}

/**
 * What to draw under a message: one chip per different emoji, the member's own first. When both members used the same emoji
 * it is one chip with a count of 2. A deleted message has none.
 */
export function reactionChips(message: Message, ownProfileId: string): ReactionChip[] {
  if (message.deleted) return [];
  const mine = myReaction(message, ownProfileId);
  const theirs = (message.senderProfileId === ownProfileId ? message.recipientReaction : message.senderReaction) ?? null;
  if (mine && theirs && mine === theirs) return [{ emoji: mine, count: 2, mine: true }];
  const chips: ReactionChip[] = [];
  if (mine) chips.push({ emoji: mine, count: 1, mine: true });
  if (theirs) chips.push({ emoji: theirs, count: 1, mine: false });
  return chips;
}

/** The animation a reaction plays when chosen: its own for the quick reactions, a pop for any other emoji. */
export function reactionEffect(emoji: string): string {
  return REACTION_EFFECTS[emoji] ?? REACTION_EFFECT_DEFAULT;
}
