package com.rider.admin.shared.time;

/** Fixed values of the timestamp handling in AdminAPI. Per-environment values live in {@link RailcabTimeProperties}. */
public final class TimeConstants {

    /** Property prefix of {@link RailcabTimeProperties}. */
    public static final String PROPERTY_PREFIX = "railcab.time";
    /** Default business zone: Ride/Payment/NMS write zone-less wall-clock in it, AdminAPI's business days follow it. */
    public static final String DEFAULT_LEGACY_ZONE = "Asia/Kolkata";
    /** Default zone in which zone-less timestamps coming from UAM are read (UNVERIFIED, see the timezone plan). */
    public static final String DEFAULT_UAM_SOURCE_ZONE = "UTC";
    /** Bean name of the {@link java.time.Clock} pinned to the legacy zone. */
    public static final String LEGACY_CLOCK_BEAN = "legacyClock";
    /** Bean name of the zone used for zone-less UAM timestamps. */
    public static final String UAM_SOURCE_ZONE_BEAN = "uamSourceZone";

    /** Numbers with an absolute value below this are epoch seconds, above it epoch milliseconds (year 5138 in seconds). */
    public static final long EPOCH_SECONDS_LIMIT = 100_000_000_000L;
    /** Digit-only strings of this length are read as epoch seconds. */
    public static final int EPOCH_SECONDS_DIGITS = 10;
    /** Digit-only strings of this length are read as epoch milliseconds. */
    public static final int EPOCH_MILLIS_DIGITS = 13;
    /** Length of a bare yyyy-MM-dd date. */
    public static final int DATE_ONLY_LENGTH = 10;
    /** Position of the separator between date and time in a yyyy-MM-dd HH:mm:ss text. */
    public static final int DATE_TIME_SEPARATOR_INDEX = 10;
    /** Fewest parts of the Java array form {@code [year,month,day,...]}. */
    public static final int ARRAY_MIN_PARTS = 3;
    /* Positions of the time parts in the Java array form {@code [year,month,day,hour,minute,second,nanos]}. */
    public static final int ARRAY_HOUR = 3;
    public static final int ARRAY_MINUTE = 4;
    public static final int ARRAY_SECOND = 5;
    public static final int ARRAY_NANO = 6;

    private TimeConstants() {
    }
}
