package com.railcab.franchise.domain.demand;

import java.util.List;

/** Sends the demand alert. Best effort: a message that cannot be sent is logged, never an error for the caller. */
public interface DemandAlertNotifier {

    /** One alert: the place that reached the organization's threshold, the rule it reached, and who receives it. */
    record DemandAlert(String tenantId, DemandAlertStore.HotPlace place, DemandAlertRule rule, List<String> recipients) {
    }

    void thresholdReached(DemandAlert alert);
}
