import { describe, expect, it } from 'vitest';

import { REACTION_EFFECT_DEFAULT, REACTION_EFFECTS, QUICK_REACTIONS } from './messages.constants';
import { myReaction, reactionChips, reactionEffect, withReaction } from './messages.helpers';
import { Message } from './messages.models';

const msg = (over: Partial<Message> = {}): Message => ({
  id: 'm1', conversationId: 'c1', senderProfileId: 'them', content: 'hi', sentAt: '2026-10-24T10:00:00Z', deleted: false, ...over,
});

describe('message reactions', () => {
  describe('myReaction', () => {
    it("is the recipient's reaction on the other member's message and the sender's on my own message", () => {
      const theirs = msg({ senderProfileId: 'them', senderReaction: '😮', recipientReaction: '👍' });
      const mine = msg({ senderProfileId: 'me', senderReaction: '❤️', recipientReaction: '🙏' });

      expect(myReaction(theirs, 'me')).toBe('👍');
      expect(myReaction(mine, 'me')).toBe('❤️');
    });

    it('is null when there is none, whether missing or null', () => {
      expect(myReaction(msg(), 'me')).toBeNull();
      expect(myReaction(msg({ recipientReaction: null }), 'me')).toBeNull();
    });
  });

  describe('withReaction', () => {
    it("sets my side and leaves the other member's and the original message alone", () => {
      const original = msg({ senderProfileId: 'them', senderReaction: '😮' });

      const reacted = withReaction(original, 'me', '👍');

      expect(reacted).toMatchObject({ senderReaction: '😮', recipientReaction: '👍' });
      expect(original.recipientReaction).toBeUndefined();
    });

    it('sets the sender side on my own message and clears with null', () => {
      const own = msg({ senderProfileId: 'me', recipientReaction: '🙏' });

      expect(withReaction(own, 'me', '❤️')).toMatchObject({ senderReaction: '❤️', recipientReaction: '🙏' });
      expect(withReaction(withReaction(own, 'me', '❤️'), 'me', null).senderReaction).toBeNull();
    });
  });

  describe('reactionChips', () => {
    it('has none without reactions and none on a deleted message', () => {
      expect(reactionChips(msg(), 'me')).toEqual([]);
      expect(reactionChips(msg({ senderReaction: '👍', deleted: true }), 'me')).toEqual([]);
    });

    it('shows my reaction first and the other member\'s after it', () => {
      const chips = reactionChips(msg({ senderProfileId: 'them', senderReaction: '😮', recipientReaction: '👍' }), 'me');

      expect(chips).toEqual([{ emoji: '👍', count: 1, mine: true }, { emoji: '😮', count: 1, mine: false }]);
    });

    it('joins the same emoji from both members into one chip with a count of two', () => {
      const chips = reactionChips(msg({ senderReaction: '❤️', recipientReaction: '❤️' }), 'me');

      expect(chips).toEqual([{ emoji: '❤️', count: 2, mine: true }]);
    });

    it("shows only the other member's reaction when I have not reacted", () => {
      expect(reactionChips(msg({ senderReaction: '😂' }), 'me')).toEqual([{ emoji: '😂', count: 1, mine: false }]);
    });
  });

  describe('reactionEffect', () => {
    it('gives each quick reaction its own animation and every other emoji a pop', () => {
      expect(reactionEffect('👍')).toBe('tilt');
      expect(reactionEffect('❤️')).toBe('beat');
      expect(reactionEffect('😂')).toBe('shake');
      expect(reactionEffect('😮')).toBe('zoom');
      expect(reactionEffect('😢')).toBe('drop');
      expect(reactionEffect('🙏')).toBe('rise');
      expect(reactionEffect('🎉')).toBe(REACTION_EFFECT_DEFAULT);
    });

    it('has an animation for every quick reaction', () => {
      for (const emoji of QUICK_REACTIONS) expect(REACTION_EFFECTS[emoji]).toBeTruthy();
    });
  });
});
