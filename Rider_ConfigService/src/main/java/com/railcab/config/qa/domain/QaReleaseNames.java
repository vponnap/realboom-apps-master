package com.railcab.config.qa.domain;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Builds release names: {@code <ENV>_<SUITE>_<MMMDD>_R<round>}, for example {@code QA_REG_OCT26_R2}. The date is the
 * UTC calendar day of the run; the round counts the releases of that environment and suite on that day.
 */
public final class QaReleaseNames {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMMdd", Locale.ENGLISH);

    private QaReleaseNames() {
    }

    /**
     * The release name.
     *
     * @param environment dev, qa, uat, local, pilot or live
     * @param suite       REGRESSION, SMOKE or OTHER
     * @param day         any instant of the run's day (UTC)
     * @param round       1 for the first release of that day, 2 for the next, ...
     * @return the name
     */
    public static String build(String environment, String suite, Instant day, int round) {
        ZonedDateTime utc = day.atZone(ZoneOffset.UTC);
        return environment.toUpperCase(Locale.ROOT) + "_" + suiteCode(suite) + "_"
                + DAY.format(utc).toUpperCase(Locale.ROOT) + "_R" + Math.max(round, 1);
    }

    /** REG, SMOKE or CUSTOM. */
    public static String suiteCode(String suite) {
        if (QaConstants.SUITE_REGRESSION.equals(suite)) {
            return "REG";
        }
        return QaConstants.SUITE_SMOKE.equals(suite) ? "SMOKE" : "CUSTOM";
    }

    /** Start of the UTC day that contains the instant. */
    public static Instant dayStart(Instant instant) {
        return instant.atZone(ZoneOffset.UTC).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    /** Start of the next UTC day (the end of the day, exclusive). */
    public static Instant dayEnd(Instant instant) {
        return instant.atZone(ZoneOffset.UTC).toLocalDate().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    }
}
