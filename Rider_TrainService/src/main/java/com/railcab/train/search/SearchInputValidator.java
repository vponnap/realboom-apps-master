package com.railcab.train.search;

import com.railcab.train.common.TrainException;
import com.railcab.train.irctc.IrctcDateUtils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Strict validation of everything a caller can send to the public search endpoints. Anything that is
 * later placed into an IRCTC URL must pass through here first. All failures are HTTP 400.
 */
public final class SearchInputValidator {

    private SearchInputValidator() {
    }

    /** Trims; null becomes the empty string. */
    public static String trim(String s) {
        return s == null ? "" : s.trim();
    }

    /** Trims and upper-cases; null becomes the empty string. */
    public static String trimUpper(String s) {
        return trim(s).toUpperCase(Locale.ROOT);
    }

    /**
     * Station code: 2 to 5 letters, normalised to upper case.
     *
     * @param raw   caller value
     * @param field parameter name used in the message
     */
    public static String stationCode(String raw, String field) {
        String v = trimUpper(raw);
        if (!SearchConstants.STATION_CODE.matcher(v).matches()) {
            throw new TrainException(field + " must be a station code of 2 to 5 letters");
        }
        return v;
    }

    /** Train number: digits only. */
    public static String trainNo(String raw) {
        String v = trim(raw);
        if (!SearchConstants.TRAIN_NO.matcher(v).matches()) {
            throw new TrainException("trainNo must contain only digits (4 to 6)");
        }
        return v;
    }

    /** Journey class code, e.g. 3A, SL, CC. */
    public static String trainClass(String raw) {
        String v = trimUpper(raw);
        if (!SearchConstants.TRAIN_CLASS.matcher(v).matches()) {
            throw new TrainException("class must be a class code of 1 to 3 letters or digits");
        }
        return v;
    }

    /** Single quota code, e.g. GN, TQ. */
    public static String quota(String raw) {
        String v = trimUpper(raw);
        if (!SearchConstants.QUOTA.matcher(v).matches()) {
            throw new TrainException("quota must be a 2 letter quota code");
        }
        return v;
    }

    /**
     * Quota list. Missing or empty becomes {@code [GN]}; duplicates are dropped; at most
     * {@link SearchConstants#MAX_QUOTAS} distinct quotas are accepted.
     */
    public static List<String> quotas(List<String> raw) {
        Set<String> out = new LinkedHashSet<>();
        if (raw != null) {
            for (String q : raw) {
                if (q == null || q.isBlank()) {
                    continue;
                }
                out.add(quota(q));
            }
        }
        if (out.isEmpty()) {
            return List.of(SearchConstants.DEFAULT_QUOTA);
        }
        if (out.size() > SearchConstants.MAX_QUOTAS) {
            throw new TrainException("At most " + SearchConstants.MAX_QUOTAS + " quotas can be requested at once");
        }
        return new ArrayList<>(out);
    }

    /**
     * Journey date in YYYYMMDD, DD-MM-YYYY or YYYY-MM-DD form; returns YYYYMMDD.
     */
    public static String date(String raw) {
        String normalized = IrctcDateUtils.normalizeDate(trim(raw));
        if (normalized == null) {
            throw new TrainException(SearchConstants.DATE_FORMAT_HINT);
        }
        return normalized;
    }

    /** Optional date: blank gives {@code null}, anything else must be a valid date. */
    public static String optionalDate(String raw) {
        return trim(raw).isEmpty() ? null : date(raw);
    }

    /** PNR: exactly 10 digits. */
    public static String pnr(String raw) {
        String v = trim(raw);
        if (!SearchConstants.PNR.matcher(v).matches()) {
            throw new TrainException("PNR must be exactly 10 digits");
        }
        return v;
    }

    /** Pin code: exactly 6 digits. */
    public static String pinCode(String raw) {
        String v = trim(raw);
        if (!SearchConstants.PIN_CODE.matcher(v).matches()) {
            throw new TrainException("PIN code must be exactly 6 digits");
        }
        return v;
    }

    /** Station autocomplete text: 2 to 50 characters. */
    public static String stationQuery(String raw) {
        String v = trim(raw);
        if (v.length() < SearchConstants.STATION_QUERY_MIN_LENGTH) {
            throw new TrainException("Query must be at least " + SearchConstants.STATION_QUERY_MIN_LENGTH + " characters");
        }
        if (v.length() > SearchConstants.STATION_QUERY_MAX_LENGTH) {
            throw new TrainException("Query must be at most " + SearchConstants.STATION_QUERY_MAX_LENGTH + " characters");
        }
        return v;
    }

    /** Station autocomplete limit: unparsable falls back to 10, then clamped to 1..20 (as in the Aditya service). */
    public static int stationLimit(String raw) {
        int parsed;
        try {
            parsed = Integer.parseInt(trim(raw));
        } catch (NumberFormatException e) {
            parsed = SearchConstants.STATION_LIMIT_DEFAULT;
        }
        return Math.min(SearchConstants.STATION_LIMIT_MAX, Math.max(1, parsed));
    }

    /** Throws "Missing required parameters: ..." when any value is blank. */
    public static void requireAll(String names, String... values) {
        for (String v : values) {
            if (v == null || v.isBlank()) {
                throw new TrainException("Missing required parameters: " + names);
            }
        }
    }
}
