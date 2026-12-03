import { describe, expect, it } from 'vitest';

import { EMOJI_CATEGORIES } from './emoji.constants';
import { insertAtCaret, isEmojiOnly, parseRecentEmoji, pushRecentEmoji } from './emoji.helpers';

describe('emoji helpers', () => {
  describe('insertAtCaret', () => {
    it('puts the emoji at the caret and moves the caret after it', () => {
      expect(insertAtCaret('hello world', 5, 5, '😊', 100)).toEqual({ text: 'hello😊 world', caret: 7 });
    });

    it('replaces a selection', () => {
      expect(insertAtCaret('hello world', 6, 11, '🌍', 100)).toEqual({ text: 'hello 🌍', caret: 8 });
    });

    it('appends when the caret is past the end and prepends when it is negative', () => {
      expect(insertAtCaret('ab', 50, 60, '😀', 100)).toEqual({ text: 'ab😀', caret: 4 });
      expect(insertAtCaret('ab', -5, -5, '😀', 100)).toEqual({ text: '😀ab', caret: 2 });
    });

    it('counts a multi-part emoji by its full length and refuses what would not fit', () => {
      expect(insertAtCaret('', 0, 0, '👩‍❤️‍👨', 100)?.caret).toBe('👩‍❤️‍👨'.length);
      expect(insertAtCaret('abcd', 4, 4, '😀', 5)).toBeNull();
      expect(insertAtCaret('abcd', 4, 4, '😀', 6)).not.toBeNull();
    });
  });

  describe('recent emoji', () => {
    it('keeps the newest first, once, within the limit', () => {
      expect(pushRecentEmoji(['😀', '😂', '❤️'], '😂', 3)).toEqual(['😂', '😀', '❤️']);
      expect(pushRecentEmoji(['😀', '😂', '❤️'], '🔥', 3)).toEqual(['🔥', '😀', '😂']);
    });

    it('reads the stored list defensively', () => {
      expect(parseRecentEmoji(null)).toEqual([]);
      expect(parseRecentEmoji('nope')).toEqual([]);
      expect(parseRecentEmoji('{"a":1}')).toEqual([]);
      expect(parseRecentEmoji('["😀",3,"🔥"]')).toEqual(['😀', '🔥']);
    });
  });

  describe('isEmojiOnly', () => {
    it('is true for one to three emoji, with or without spaces', () => {
      expect(isEmojiOnly('😀')).toBe(true);
      expect(isEmojiOnly('😀😂')).toBe(true);
      expect(isEmojiOnly(' 😀 😂 ❤️ ')).toBe(true);
    });

    it('counts a joined, skin-toned or flag emoji as one', () => {
      expect(isEmojiOnly('👩‍❤️‍👨')).toBe(true);
      expect(isEmojiOnly('👍🏽')).toBe(true);
      expect(isEmojiOnly('🇮🇳')).toBe(true);
      expect(isEmojiOnly('👍🏽🇮🇳👩‍❤️‍👨')).toBe(true);
    });

    it('is false for more than three emoji, for any text, and for nothing', () => {
      expect(isEmojiOnly('😀😀😀😀')).toBe(false);
      expect(isEmojiOnly('hi 😀')).toBe(false);
      expect(isEmojiOnly('😀 hi')).toBe(false);
      expect(isEmojiOnly('1')).toBe(false);
      expect(isEmojiOnly('')).toBe(false);
      expect(isEmojiOnly(null)).toBe(false);
      expect(isEmojiOnly(undefined)).toBe(false);
    });
  });

  it('every category has a name, an icon and emoji without repeats', () => {
    const keys = EMOJI_CATEGORIES.map((c) => c.key);
    expect(new Set(keys).size).toBe(keys.length);
    for (const category of EMOJI_CATEGORIES) {
      expect(category.labelKey).toContain(category.key);
      expect(category.icon).toBeTruthy();
      expect(category.emojis.length).toBeGreaterThan(10);
      expect(new Set(category.emojis).size).toBe(category.emojis.length);
    }
  });
});
