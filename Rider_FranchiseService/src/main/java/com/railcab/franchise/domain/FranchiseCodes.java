package com.railcab.franchise.domain;

import java.util.Locale;

/** Builds franchise codes such as {@code RBM-00001}: pure, no lookups. */
public final class FranchiseCodes {

    private FranchiseCodes() {
    }

    /** Everything before the number: {@code RBM-}. */
    public static String stem(FranchiseSettings settings) {
        return settings.prefix().trim().toUpperCase(Locale.ROOT) + FranchiseConstants.CODE_SEPARATOR;
    }

    public static String code(FranchiseSettings settings, long number) {
        return stem(settings) + String.format("%0" + settings.digits() + "d", number);
    }
}
