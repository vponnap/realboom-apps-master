package com.railcab.franchise.domain.onboarding;

import java.util.regex.Pattern;

/** The shape and ISO 7064 MOD 97-10 check digits of an IBAN. Pure. */
public final class Iban {

    private static final Pattern SHAPE = Pattern.compile(OnboardingConstants.IBAN_PATTERN);
    private static final int LETTER_BASE = 10;

    private Iban() {
    }

    /** True when the (already normalised: upper case, no spaces) value has an IBAN's shape and its check digits are right. */
    public static boolean isValid(String iban) {
        return iban != null && SHAPE.matcher(iban).matches() && checksumHolds(iban);
    }

    /** The first four characters moved to the end, letters turned into numbers (A=10 ... Z=35), and the whole taken mod 97 must be 1. */
    static boolean checksumHolds(String iban) {
        String rearranged = iban.substring(OnboardingConstants.IBAN_HEAD) + iban.substring(0, OnboardingConstants.IBAN_HEAD);
        int remainder = 0;
        for (int i = 0; i < rearranged.length(); i++) {
            char c = rearranged.charAt(i);
            int value = Character.isDigit(c) ? c - '0' : c - 'A' + LETTER_BASE;
            int scale = value >= LETTER_BASE ? 100 : 10;
            remainder = (remainder * scale + value) % OnboardingConstants.IBAN_MODULUS;
        }
        return remainder == OnboardingConstants.IBAN_REMAINDER;
    }
}
