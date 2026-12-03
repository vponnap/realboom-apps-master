package com.railcab.wallet.application.readiness;

/** Outcome of one readiness check (docs/APPLICATION_READINESS.md). Facts only: no severity. */
public enum ReadinessStatus {
    /** The configuration step is done. */
    PASS,
    /** The configuration step is missing or wrong. */
    FAIL,
    /** Done, but with something worth a look (not used by the wallet's first-release checks). */
    WARN,
    /** Could not be evaluated (a query failed or ran out of time). */
    UNKNOWN,
    /** The application does not use this service (an unknown application code). */
    NOT_APPLICABLE
}
