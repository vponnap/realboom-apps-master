package com.railcab.reports.readiness.domain;

import java.time.Instant;
import java.util.List;

/**
 * The reports module's readiness facts for one application and one organization.
 *
 * @param service         always {@link ReadinessConstants#SERVICE}
 * @param applicationCode the application asked about
 * @param tenantId        the organization asked about
 * @param evaluatedAt     when the facts were read (UTC, whole seconds)
 * @param checks          one entry per reports check id, in a fixed order
 */
public record ReadinessReport(String service, String applicationCode, String tenantId, Instant evaluatedAt,
        List<ReadinessCheck> checks) {

    /** Copies the checks so the report is immutable. */
    public ReadinessReport {
        checks = checks == null ? List.of() : List.copyOf(checks);
    }
}
