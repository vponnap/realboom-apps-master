package com.railcab.train.admin.vikalp;

/** Fixed values of the admin Vikalp list. */
public final class AdminVikalpConstants {

    /** Booking status that marks a Vikalp opt-in (see CancellationConstants.BOOKING_VIKALP_OPTED). */
    public static final String STATUS_VIKALP_OPTED = "VIKALP_OPTED";
    /** Key of the opt-in history inside the stored booking response. */
    public static final String SELECTIONS_FIELD = "vikalp_selections";
    public static final int DEFAULT_PAGE_SIZE = 20;

    private AdminVikalpConstants() {
    }
}
