package com.railcab.train.booking;

import java.time.Duration;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** Constants shared by the booking features (status codes, validation patterns, timeouts). */
public final class BookingConstants {

    private BookingConstants() {
    }

    /** Allowed shape of a client transaction id (also what we generate). */
    public static final Pattern CLIENT_TXN_ID_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{8,64}$");
    /** Numeric booking id in a path. */
    public static final Pattern NUMERIC_ID_PATTERN = Pattern.compile("^\\d{1,18}$");
    /** Bytes of randomness in the callback nonce (hex-encoded to twice as many characters). */
    public static final int CALLBACK_NONCE_BYTES = 32;

    public static final String IRCTC_PENDING = "PENDING";
    public static final String IRCTC_SUCCESS = "SUCCESS";
    public static final String IRCTC_FAILED = "FAILED";
    public static final String IRCTC_CANCELLED = "CANCELLED";
    public static final String PAYMENT_PENDING = "PENDING";
    public static final String PAYMENT_PAID = "PAID";
    public static final String CURRENCY_INR = "INR";
    public static final String SYSTEM_ACTOR = "system";

    /** Classes for which IRCTC accepts a catering (food) choice. */
    public static final List<String> CATERING_CLASSES = List.of("CC", "EC", "EA", "EV", "3A", "2A", "1A");
    /** Classes where only the window-side berth choice is valid. */
    public static final List<String> WINDOW_SIDE_ONLY_CLASSES = List.of("CC", "EC", "2S");
    public static final Set<String> VALID_CONCESSIONS = Set.of("SRCTNW", "PSRCTW", "SRCTZN", "PSRCTN", "NOCONC");
    public static final Set<String> VALID_FOOD_CHOICES = Set.of("V", "N", "D", "J", "F", "G", "T", "E");

    /** Journey-type display order for linked cab entries. */
    public static final List<String> JOURNEY_TYPE_ORDER = List.of("home_to_station", "station_to_home");

    public static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    /** Tabs of the ticket list. */
    public static final String TAB_UPCOMING = "upcoming";
    public static final String TAB_PAST = "past";
    public static final String TAB_CANCELED = "canceled";
    public static final List<String> PAST_EXCLUDED_STATUSES = List.of("CANCELLED", "FAILED");
    public static final List<String> CANCELED_STATUSES = List.of("CANCELLED", "FAILED");
    public static final List<String> UPCOMING_EXCLUDED_STATUSES = List.of("CANCELLED", "FAILED", "PENDING");
    public static final int MAX_PAGE_SIZE = 50;

    public static final Duration VALIDATE_FARE_TIMEOUT = Duration.ofSeconds(8);
    public static final Duration INITIATE_FARE_TIMEOUT = Duration.ofSeconds(10);
    public static final Duration AADHAAR_TIMEOUT = Duration.ofSeconds(10);

    /** Regex pulling the per-person insurance rate out of IRCTC's fare message. */
    public static final Pattern INSURANCE_RATE_PATTERN =
            Pattern.compile("(?:\u20B9|Rs\\.?)\\s*(\\d+(?:\\.\\d+)?)\\s*/person", Pattern.CASE_INSENSITIVE);

    /** Path under the public base URL for the signed web view and return links. */
    public static final String PUBLIC_BOOKINGS_PATH = "/api/v1/train/public/bookings/";

    /** Signature algorithm of the web view and return links. */
    public static final String CALLBACK_HMAC_ALGORITHM = "HmacSHA256";
    /** Purpose bound into a web view link signature, so a web view link can not be used as a return link. */
    public static final String CALLBACK_PURPOSE_WEBVIEW = "webview";
    /** Purpose bound into a return link signature. */
    public static final String CALLBACK_PURPOSE_RETURN = "return";
    /** One message for every payment verification failure, so the reason is not revealed to the caller. */
    public static final String MSG_PAYMENT_NOT_VERIFIED = "Payment could not be verified";
}
