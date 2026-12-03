package com.matrimonial.api.util;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Finds phone numbers, e-mail addresses, links and social handles typed into free text. A customer's contact details are never
 * shared between customers (introductions go through the managing agent), so text that carries them is refused wherever one
 * customer's words reach another: the about-me text, chat messages and success stories.
 *
 * <p>Pure and stateless. It is deliberately tolerant of spacing and of spelled-out digits ("nine eight seven...") but only
 * flags digit runs of ten or more, so ages, heights, years and incomes are left alone.
 */
public final class ContactInfoDetector {

    /** Fewest digits in one run (separators ignored) that count as a phone number. */
    private static final int MIN_PHONE_DIGITS = 10;

    private static final Pattern EMAIL = Pattern.compile(
            "[\\w.+-]+\\s*(?:@|\\(\\s*at\\s*\\)|\\[\\s*at\\s*\\])\\s*[\\w-]+\\s*(?:\\.|\\(\\s*dot\\s*\\)|\\[\\s*dot\\s*\\])\\s*[a-z]{2,}",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern LINK = Pattern.compile(
            "(?:https?://|www\\.|\\b(?:wa|t)\\.me/|\\b(?:bit\\.ly|tinyurl\\.com|instagram\\.com|facebook\\.com)/)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern HANDLE = Pattern.compile("(?<![\\w])@[A-Za-z0-9_.]{3,}");
    private static final Pattern DIGIT_RUN = Pattern.compile("(?:\\d[\\s.\\-_()/*,]*){" + MIN_PHONE_DIGITS + ",}");
    private static final Pattern DIGIT_WORD = Pattern.compile(
            "\\b(zero|one|two|three|four|five|six|seven|eight|nine)\\b", Pattern.CASE_INSENSITIVE);
    private static final Map<String, String> DIGIT_WORDS = Map.ofEntries(
            Map.entry("zero", "0"), Map.entry("one", "1"), Map.entry("two", "2"), Map.entry("three", "3"),
            Map.entry("four", "4"), Map.entry("five", "5"), Map.entry("six", "6"), Map.entry("seven", "7"),
            Map.entry("eight", "8"), Map.entry("nine", "9"));

    private ContactInfoDetector() {
    }

    /** True when {@code text} appears to carry a phone number, e-mail address, link or handle. Null and blank are clean. */
    public static boolean containsContactInfo(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        if (EMAIL.matcher(text).find() || LINK.matcher(text).find() || HANDLE.matcher(text).find()) {
            return true;
        }
        return DIGIT_RUN.matcher(spellOutDigits(asciiDigits(text))).find();
    }

    /** Maps digits of any script (Devanagari, Telugu, Arabic-Indic ...) to ASCII so they are counted like the rest. */
    private static String asciiDigits(String text) {
        StringBuilder out = new StringBuilder(text.length());
        text.codePoints().forEach(cp -> {
            int digit = Character.digit(cp, 10);
            if (digit >= 0 && !(cp >= '0' && cp <= '9')) {
                out.append((char) ('0' + digit));
            } else {
                out.appendCodePoint(cp);
            }
        });
        return out.toString();
    }

    private static String spellOutDigits(String text) {
        return DIGIT_WORD.matcher(text).replaceAll(m -> DIGIT_WORDS.get(m.group(1).toLowerCase(Locale.ROOT)));
    }
}
