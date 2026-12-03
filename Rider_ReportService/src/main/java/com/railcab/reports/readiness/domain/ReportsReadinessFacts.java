package com.railcab.reports.readiness.domain;

import java.util.Optional;

/**
 * Everything the reports checks are decided from, each part read independently (one failing query leaves only the
 * checks that need it UNKNOWN).
 *
 * @param systemConfiguration  the product's system configuration (empty when there is none)
 * @param customFields         number of custom field definitions
 * @param templates            number of active, non-deleted templates
 * @param reportConfigurations number of report configurations
 */
public record ReportsReadinessFacts(
        ReadinessFact<Optional<ReportsReadinessPort.SystemConfigurationFacts>> systemConfiguration,
        ReadinessFact<Integer> customFields, ReadinessFact<Integer> templates,
        ReadinessFact<Integer> reportConfigurations) {
}
