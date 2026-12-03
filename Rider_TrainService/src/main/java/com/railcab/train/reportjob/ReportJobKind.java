package com.railcab.train.reportjob;

import java.util.Locale;
import java.util.Optional;

/** The reports that can be generated as a background job (the existing train admin reports). */
public enum ReportJobKind {
    /** Cancellations and refunds. */
    TDR,
    /** Confirmation, cancellation and refund rates. */
    PERFORMANCE,
    /** Bookings and revenue per travel class. */
    CLASS_DISTRIBUTION;

    /**
     * @param value client text, case-insensitive; {@code -} is accepted for {@code _}
     * @return the kind, or empty when unknown
     */
    public static Optional<ReportJobKind> parse(String value) {
        if (value == null) {
            return Optional.empty();
        }
        String normalised = value.trim().toUpperCase(Locale.ROOT).replace('-', '_');
        for (ReportJobKind kind : values()) {
            if (kind.name().equals(normalised)) {
                return Optional.of(kind);
            }
        }
        return Optional.empty();
    }
}
