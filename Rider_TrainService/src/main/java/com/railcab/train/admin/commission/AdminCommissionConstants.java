package com.railcab.train.admin.commission;

import java.util.Set;

/** Class groups and caps of the class commission rules. */
public final class AdminCommissionConstants {

    /** AC classes. */
    public static final Set<String> AC_CLASSES = Set.of("1A", "EC", "2A", "3A", "3E", "CC");
    /** Non-AC classes. */
    public static final Set<String> NON_AC_CLASSES = Set.of("FC", "SL", "2S");
    /** Highest commission value allowed for an AC class. */
    public static final int AC_CAP = 40;
    /** Highest commission value allowed for a non-AC class. */
    public static final int NON_AC_CAP = 20;
    /** Accepted commission types. */
    public static final String TYPE_PATTERN = "flat|percentage";

    private AdminCommissionConstants() {
    }
}
