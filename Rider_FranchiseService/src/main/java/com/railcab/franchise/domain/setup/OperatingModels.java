package com.railcab.franchise.domain.setup;

import java.util.Locale;
import java.util.Set;

/** The operating model values UAM answers, read safely: anything unknown or missing counts as company-run (DIRECT). */
public final class OperatingModels {

    public static final String DIRECT = "DIRECT";
    public static final String FRANCHISE = "FRANCHISE";
    public static final String HYBRID = "HYBRID";

    private static final Set<String> KNOWN = Set.of(DIRECT, FRANCHISE, HYBRID);

    private OperatingModels() {
    }

    /** The model in upper case, or DIRECT when it is blank or not one of the three. */
    public static String normalize(String model) {
        String value = model == null ? "" : model.trim().toUpperCase(Locale.ROOT);
        return KNOWN.contains(value) ? value : DIRECT;
    }

    /** True for the models that sell through franchises somewhere. */
    public static boolean usesFranchises(String model) {
        String value = normalize(model);
        return value.equals(FRANCHISE) || value.equals(HYBRID);
    }
}
