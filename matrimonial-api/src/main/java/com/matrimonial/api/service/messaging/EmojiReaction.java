package com.matrimonial.api.service.messaging;

import java.text.BreakIterator;
import java.util.Locale;

import com.matrimonial.api.exception.InvalidMessageException;

/**
 * What may be used as a reaction: exactly one emoji. A flag, a skin-toned emoji and a joined one (a couple, a family) are
 * one emoji each; letters, digits, text and several emoji are not accepted, so a reaction can never carry a message of its own.
 */
final class EmojiReaction {

    /** Longest accepted text (the longest joined emoji sequences are well under this). */
    static final int MAX_LENGTH = 32;

    /** Below the copyright sign there is no emoji worth a reaction (digits, # and * only start keycaps). */
    private static final int FIRST_EMOJI_CODE_POINT = 0xA9;

    private EmojiReaction() {
    }

    /**
     * The emoji, trimmed.
     *
     * @throws InvalidMessageException when the text is not exactly one emoji
     */
    static String require(String raw) {
        String text = raw == null ? "" : raw.trim();
        if (!isSingleEmoji(text)) {
            throw new InvalidMessageException("A reaction must be a single emoji");
        }
        return text;
    }

    /** True when the text is exactly one user-perceived character and it is an emoji. */
    static boolean isSingleEmoji(String text) {
        if (text == null || text.isEmpty() || text.length() > MAX_LENGTH) {
            return false;
        }
        int first = text.codePointAt(0);
        if (first < FIRST_EMOJI_CODE_POINT || !Character.isEmoji(first)) {
            return false;
        }
        BreakIterator graphemes = BreakIterator.getCharacterInstance(Locale.ROOT);
        graphemes.setText(text);
        graphemes.next();
        return graphemes.next() == BreakIterator.DONE;
    }
}
