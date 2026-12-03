package com.railcab.train.search;

import java.time.Duration;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Constants of the train search feature: cache lifetimes, IRCTC timeouts, fan-out limits, input
 * formats and display labels.
 */
public final class SearchConstants {

    private SearchConstants() {
    }

    // ---- cache lifetimes (same as the Aditya service) ----
    /** Train list between two stations. */
    public static final Duration TRAIN_LIST_TTL = Duration.ofMinutes(10);
    /** Full station timetable of a train. */
    public static final Duration SCHEDULE_TTL = Duration.ofHours(2);
    /** Fare and seat availability for one train/class/quota/date. */
    public static final Duration AVAILABILITY_TTL = Duration.ofMinutes(5);

    // ---- IRCTC call timeouts ----
    public static final Duration TRAIN_LIST_TIMEOUT = Duration.ofSeconds(2);
    public static final Duration SCHEDULE_TIMEOUT = Duration.ofSeconds(3);
    public static final Duration AVAILABILITY_TIMEOUT = Duration.ofSeconds(3);
    public static final Duration BOARDING_TIMEOUT = Duration.ofSeconds(4);
    public static final Duration SCHEDULE_ENQUIRY_TIMEOUT = Duration.ofSeconds(6);
    public static final Duration PNR_TIMEOUT = Duration.ofSeconds(5);
    public static final Duration GST_PIN_TIMEOUT = Duration.ofSeconds(5);

    // ---- search deadline and fan-out ----
    /** Overall budget for one search; trains not finished by then are returned as partial stubs. */
    public static final long SEARCH_DEADLINE_MS = 5000;
    public static final long SCHEDULE_MARGIN_MS = 1500;
    public static final long AVAILABILITY_MARGIN_MS = 500;
    public static final long PAIR_MARGIN_MS = 300;
    public static final int MAX_WORKERS_TRAINS = 5;
    public static final int MAX_WORKERS_SCHEDULE = 5;
    public static final int MAX_WORKERS_CALENDAR = 5;

    // ---- availability calendar ----
    public static final int CALENDAR_WINDOW_DAYS = 6;
    public static final int CALENDAR_DEFAULT_ARP_DAYS = 120;
    /** Upper bound on the advance reservation period taken from IRCTC, so a bad value cannot cause a huge fan-out. */
    public static final int CALENDAR_MAX_ARP_DAYS = 365;

    // ---- input rules ----
    public static final String DEFAULT_QUOTA = "GN";
    public static final int MAX_QUOTAS = 5;
    public static final int STATION_QUERY_MIN_LENGTH = 2;
    public static final int STATION_QUERY_MAX_LENGTH = 50;
    public static final int STATION_LIMIT_DEFAULT = 10;
    public static final int STATION_LIMIT_MAX = 20;
    public static final Pattern STATION_CODE = Pattern.compile("^[A-Z]{2,5}$");
    public static final Pattern TRAIN_NO = Pattern.compile("^\\d{4,6}$");
    public static final Pattern TRAIN_CLASS = Pattern.compile("^[A-Z0-9]{1,3}$");
    public static final Pattern QUOTA = Pattern.compile("^[A-Z]{2}$");
    public static final Pattern PNR = Pattern.compile("^\\d{10}$");
    public static final Pattern PIN_CODE = Pattern.compile("^\\d{6}$");

    public static final String DATE_FORMAT_HINT = "Invalid date format. Use YYYYMMDD, DD-MM-YYYY, or YYYY-MM-DD";

    /** Zone in which "today" is evaluated when a schedule is requested without a date. */
    public static final ZoneId INDIA_ZONE = ZoneId.of("Asia/Kolkata");

    // ---- IRCTC paths (relative to IrctcProperties.baseUrl / userRegBaseUrl) ----
    public static final String PATH_TRAINS_BETWEEN = "/tatwnstns/";
    public static final String PATH_SCHEDULE = "/trnscheduleEnq/";
    public static final String PATH_AVAILABILITY = "/avlFareenquiry/";
    public static final String PATH_BOARDING = "/boardingstationenq/";
    public static final String PATH_PNR = "/pnrenquiry/";
    public static final String PATH_PIN = "/pin/";

    // ---- display ----
    public static final int FEW_SEATS_THRESHOLD = 10;
    public static final String LABEL_FEW_SEATS = "Few Seats";
    public static final String LABEL_AVAILABLE = "Available";
    public static final String LABEL_RAC = "RAC";
    public static final String LABEL_WAITLIST = "Waitlist";
    public static final String LABEL_NOT_AVAILABLE = "Not Available";

    public static final Map<String, String> BERTH_LABELS = Map.ofEntries(
            Map.entry("LB", "Lower"),
            Map.entry("MB", "Middle"),
            Map.entry("UB", "Upper"),
            Map.entry("SL", "Side Lower"),
            Map.entry("SU", "Side Upper"),
            Map.entry("WS", "Window Side"),
            Map.entry("CB", "Cabin"),
            Map.entry("CP", "Coupe"),
            Map.entry("SM", "Side Middle"));

    public static final List<String> DAY_ABBREVIATIONS = List.of("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun");
    public static final List<String> SCHEDULE_WEEKDAYS = List.of("SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT");
    public static final List<String> SCHEDULE_MONTHS =
            List.of("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC");

    /** Length of one search rate-limit window. */
    public static final long RATE_LIMIT_WINDOW_SECONDS = 60;
    /** Proxy header whose first address identifies the caller for rate limiting. */
    public static final String FORWARDED_FOR_HEADER = "X-Forwarded-For";
}
