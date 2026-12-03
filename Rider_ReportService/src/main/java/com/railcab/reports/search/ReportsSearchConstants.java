package com.railcab.reports.search;

/** Fixed values of the report service's search publishing. */
public final class ReportsSearchConstants {

    /** Default approximate cap on the search stream's length (XADD MAXLEN ~); see ReportsSearchProperties. */
    public static final long DEFAULT_STREAM_MAX_LENGTH = 100_000L;

    private ReportsSearchConstants() {
    }
}
