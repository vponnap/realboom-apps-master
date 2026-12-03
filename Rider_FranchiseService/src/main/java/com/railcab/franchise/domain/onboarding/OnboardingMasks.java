package com.railcab.franchise.domain.onboarding;

/** Masks identity and bank numbers so only their last characters show. Pure. */
public final class OnboardingMasks {

    private OnboardingMasks() {
    }

    /**
     * A KYC document number as {@code XXXX} plus its last four characters (the prefix is fixed, so the length is not told); a number
     * of four characters or fewer is masked entirely. Null stays null.
     */
    public static String kycNumber(String number) {
        if (number == null) {
            return null;
        }
        if (number.length() <= OnboardingConstants.VISIBLE_TAIL) {
            return String.valueOf(OnboardingConstants.MASK_CHAR).repeat(number.length());
        }
        return OnboardingConstants.KYC_MASK_PREFIX + number.substring(number.length() - OnboardingConstants.VISIBLE_TAIL);
    }

    /**
     * Every character but the last four replaced with {@code X} ({@code 50100012345678} becomes {@code XXXXXXXXXX5678}); a value of
     * four characters or fewer is masked entirely. Null stays null.
     */
    public static String tail(String value) {
        if (value == null) {
            return null;
        }
        int hidden = Math.max(value.length() - OnboardingConstants.VISIBLE_TAIL, 0);
        if (hidden == 0) {
            return String.valueOf(OnboardingConstants.MASK_CHAR).repeat(value.length());
        }
        return String.valueOf(OnboardingConstants.MASK_CHAR).repeat(hidden) + value.substring(hidden);
    }
}
