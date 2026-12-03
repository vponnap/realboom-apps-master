package com.railcab.franchise.domain;

/**
 * Writes a phone number the way the franchise records keep it, so a number typed as "9000055109" and one sent as "+919000055107" are
 * stored alike (E.164: a plus sign, the country calling code, the number). Pure and stateless. It does not decide whether a number is
 * real: a text it cannot make sense of is returned as typed (trimmed), and the login service that receives it stays the judge.
 */
public final class PhoneText {

    /** Digits of a national number in the platform's home market (India), the length a number has without the calling code. */
    private static final int NATIONAL_NUMBER_DIGITS = 10;

    private PhoneText() {
    }

    /**
     * The number in E.164 form.
     *
     * @param raw                the number as typed or sent; spaces, dashes, dots and brackets are ignored
     * @param defaultCallingCode the calling code given to a ten-digit national number (for example {@code 91})
     * @return the number, or {@code null} for a null or blank text; the trimmed text when its shape is not recognised
     */
    public static String toE164(String raw, String defaultCallingCode) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String text = raw.trim();
        String digits = text.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) {
            return text;
        }
        if (text.startsWith("+")) {
            return "+" + digits;
        }
        if (digits.startsWith("00")) {
            return "+" + digits.substring(2);
        }
        if (digits.length() == NATIONAL_NUMBER_DIGITS) {
            return "+" + defaultCallingCode + digits;
        }
        if (digits.length() == defaultCallingCode.length() + NATIONAL_NUMBER_DIGITS && digits.startsWith(defaultCallingCode)) {
            return "+" + digits;
        }
        return text;
    }
}
