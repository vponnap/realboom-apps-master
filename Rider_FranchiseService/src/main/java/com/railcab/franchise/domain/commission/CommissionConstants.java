package com.railcab.franchise.domain.commission;

import java.util.EnumSet;
import java.util.Set;

/** Fixed values of the commission engine. Rates themselves are plan data, never constants. */
public final class CommissionConstants {

    /** Basis points in a whole: the lines of a plan add up to this. */
    public static final int BASIS_POINTS_TOTAL = 10_000;

    /** Money is kept to two decimals. */
    public static final int MONEY_SCALE = 2;

    /** Precision used for the intermediate division of a GST-inclusive amount, before rounding to {@link #MONEY_SCALE}. */
    public static final int GST_DIVISION_SCALE = 10;

    /** Prefix of the event id under which the reversing entries of an event are posted. */
    public static final String REVERSAL_EVENT_PREFIX = "reversal:";

    /** Parties that exist only in a franchise: a company-run sale (no franchise) never books a share to them. */
    public static final Set<CommissionParty> FRANCHISE_ONLY_PARTIES = EnumSet.of(CommissionParty.OWNER, CommissionParty.AGENT);

    private CommissionConstants() {
    }
}
