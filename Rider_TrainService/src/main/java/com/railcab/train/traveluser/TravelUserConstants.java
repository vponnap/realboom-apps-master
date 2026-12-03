package com.railcab.train.traveluser;

/** Constants for saved passengers (travel users). */
public final class TravelUserConstants {

    private TravelUserConstants() {
    }

    /** IRCTC gender codes: M, F, T (see {@code IrctcConstants.GENDERS}). */
    public static final String GENDER_PATTERN = "^[MFT]$";
    /** Food choice codes accepted for a saved passenger: V (veg), N (non-veg), D (no food). */
    public static final String FOOD_PATTERN = "^[VND]$";
    /** Oldest age accepted. */
    public static final int MAX_AGE = 125;
    /** How many passengers one user may save. */
    public static final long MAX_PER_USER = 50;
    /** Shortest accepted name. */
    public static final int MIN_NAME_LENGTH = 2;
    /** Longest accepted name (column length). */
    public static final int MAX_NAME_LENGTH = 200;
}
