package com.railcab.franchise.domain.location;

/** Fixed values of the locations reference and of its import. */
public final class LocationConstants {

    public static final int MAX_CODE_LENGTH = 40;
    public static final int MAX_NAME_LENGTH = 200;
    public static final int MAX_SORT_ORDER = 1_000_000;
    /** The deepest chain a place can have (state, district, mandal, village); a safety stop for walks up the parents. */
    public static final int MAX_DEPTH = 6;

    /** Largest number of rows one import may carry; bigger files are split into several imports (imports are idempotent). */
    public static final int IMPORT_MAX_ROWS = 5_000;
    /** Largest CSV text one import may carry, in characters. */
    public static final int IMPORT_MAX_CSV_CHARS = 2_000_000;
    /** Errors listed in an import answer; the count of all errors is always given. */
    public static final int IMPORT_MAX_ERRORS_LISTED = 200;

    /** Audit subject types of this feature. */
    public static final String AUDIT_LOCATION = "LOCATION";
    public static final String AUDIT_LOCATION_IMPORT = "LOCATION_IMPORT";
    public static final String AUDIT_PLAN = "FRANCHISE_PLAN";

    /** Message used when a location is held by plans; deliberately says nothing about whose plans. */
    /** Said when a place of the same type and name already sits under the same parent: {0} type, {1} name, {2} where, {3} code. */
    public static final String DUPLICATE_NAME_MESSAGE = "A {0} named \"{1}\" already exists {2} (code {3}). Use that place instead of adding it again.";
    public static final String DUPLICATE_UNDER_COUNTRY = "in this country";
    public static final String DUPLICATE_UNDER_PARENT_PREFIX = "under ";
    public static final String IN_USE_MESSAGE = "The location is used by franchise plans and cannot be deactivated";

    private LocationConstants() {
    }
}
