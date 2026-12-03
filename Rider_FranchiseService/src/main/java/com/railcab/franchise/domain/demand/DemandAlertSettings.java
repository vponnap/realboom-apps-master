package com.railcab.franchise.domain.demand;

/** Where an organization's demand alert rule comes from (its settings in Rider_ConfigService, or the service's defaults). */
public interface DemandAlertSettings {

    /** The organization's rule; never null. Values out of range are replaced by the defaults. */
    DemandAlertRule rule(String tenantId);
}
