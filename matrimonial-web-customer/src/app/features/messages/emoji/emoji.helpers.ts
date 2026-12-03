import { EMOJI_ONLY_MAX } from './emoji.constants';

/** The text with the emoji put where the caret (or the selection) was, and where the caret goes next. */
export interface EmojiInsertion {
  text: string;
  caret: number;
}

/**
 * Puts an emoji into the text at the caret, replacing any selection. Returns null when the result would be longer than the
 * message box allows (nothing is inserted then). A selection start or end outside the text is clamped to it.
 */
export function insertAtCaret(text: string, selectionStart: number, selectionEnd: number, emoji: string, maxLength: number): EmojiInsertion | null {
  const start = Math.min(Math.max(selectionStart, 0), text.length);
  const end = Math.min(Math.max(selectionEnd, start), text.length);
  const result = text.slice(0, start) + emoji + text.slice(end);
  if (result.length > maxLength) return null;
  return { text: result, caret: start + emoji.length };
}

/** The emoji moved to the front of the recent list, once, and the list cut to `max`. */
export function pushRecentEmoji(recent: readonly string[], emoji: string, max: number): string[] {
  return [emoji, ...recent.filter((e) => e !== emoji)].slice(0, max);
}

/** The stored list of recent emoji; anything that is not a list of text (or is unreadable) is an empty list. */
export function parseRecentEmoji(raw: string | null): string[] {
  if (!raw) return [];
  try {
    const parsed: unknown = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed.filter((v): v is string => typeof v === 'string') : [];
  } catch {
    return [];
  }
}

/** One emoji: a pictograph or flag with its modifiers (skin tone, variation selector, keycap), joined by zero-width joiners. */
const EMOJI = String.raw`(?:\p{Regional_Indicator}{2}|[#*0-9]️?⃣|\p{Extended_Pictographic}(?:️|\p{Emoji_Modifier})?(?:‍\p{Extended_Pictographic}(?:️|\p{Emoji_Modifier})?)*)`;
const EMOJI_ONLY = new RegExp(`^(?:${EMOJI}\\s*)+$`, 'u');
const EMOJI_EACH = new RegExp(EMOJI, 'gu');

/** True when the text is nothing but one to {@link EMOJI_ONLY_MAX} emoji (spaces between them allowed): shown large, like a sticker. */
export function isEmojiOnly(text: string | null | undefined): boolean {
  const trimmed = (text ?? '').trim();
  if (!trimmed || !EMOJI_ONLY.test(trimmed)) return false;
  return (trimmed.match(EMOJI_EACH) ?? []).length <= EMOJI_ONLY_MAX;
}
