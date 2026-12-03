package com.railcab.franchise.domain.demand;

import java.util.List;

/**
 * One organization's rule for the demand alert: a place no franchise covers is reported once it has {@code threshold} votes
 * for an application within the last {@code windowDays} days, and the same place and application are not reported again for
 * {@code repeatDays} days.
 *
 * @param threshold  votes needed; 0 switches the alert off for the organization
 * @param windowDays the days the votes are counted over (1 to {@link DemandConstants#ALERT_MAX_DAYS})
 * @param repeatDays the days before the same place and application may be reported again (1 to {@link DemandConstants#ALERT_MAX_DAYS})
 * @param recipients the addresses the alert goes to; empty means the organization's support email
 */
public record DemandAlertRule(int threshold, int windowDays, int repeatDays, List<String> recipients) {

    public DemandAlertRule {
        recipients = recipients == null ? List.of() : List.copyOf(recipients);
    }

    /** True when the organization wants the alert. */
    public boolean enabled() {
        return threshold > 0;
    }
}
