package com.railcab.wallet.application.statement;

import com.railcab.wallet.application.Inputs;

import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;

/**
 * A calendar month in the statement time zone, as the pair of UTC instants that bound it (entries are stored in UTC).
 * The start is midnight of the first day in the zone, the end is midnight of the first day of the next month, exclusive.
 *
 * @param month month
 * @param zone  zone whose midnight cuts the months
 * @param from  first instant (inclusive)
 * @param to    first instant of the next month (exclusive)
 */
public record StatementPeriod(YearMonth month, ZoneId zone, Instant from, Instant to) {

    /** Earliest year a statement may ask for. */
    public static final int MIN_YEAR = 2000;
    /** Latest year a statement may ask for. */
    public static final int MAX_YEAR = 2200;

    /**
     * @param month {@code YYYY-MM}; null or blank means the current month in the zone
     * @param zone  statement zone
     * @param clock service clock
     * @return the period; VALIDATION_ERROR for a malformed month or a year outside 2000..2200
     */
    public static StatementPeriod of(String month, ZoneId zone, Clock clock) {
        YearMonth ym;
        if (month == null || month.isBlank()) {
            ym = YearMonth.now(clock.withZone(zone));
        } else {
            try {
                ym = YearMonth.parse(month.trim());
            } catch (DateTimeParseException e) {
                throw Inputs.invalid("month must look like 2026-10");
            }
        }
        return of(ym, zone);
    }

    /**
     * @param month month
     * @param zone  statement zone
     * @return the period
     */
    public static StatementPeriod of(YearMonth month, ZoneId zone) {
        requireYear(month.getYear());
        return new StatementPeriod(month, zone, month.atDay(1).atStartOfDay(zone).toInstant(),
                month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant());
    }

    /**
     * @param year year
     * @throws com.railcab.wallet.domain.WalletDomainException VALIDATION_ERROR outside 2000..2200
     */
    public static void requireYear(int year) {
        if (year < MIN_YEAR || year > MAX_YEAR) {
            throw Inputs.invalid("year must be between " + MIN_YEAR + " and " + MAX_YEAR);
        }
    }
}
