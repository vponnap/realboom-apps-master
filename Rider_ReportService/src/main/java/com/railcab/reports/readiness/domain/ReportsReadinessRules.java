package com.railcab.reports.readiness.domain;

import static com.railcab.reports.readiness.domain.ReadinessConstants.CONFIGURATION_EXISTS;
import static com.railcab.reports.readiness.domain.ReadinessConstants.CONNECTION_TESTED;
import static com.railcab.reports.readiness.domain.ReadinessConstants.CUSTOM_FIELDS_EXIST;
import static com.railcab.reports.readiness.domain.ReadinessConstants.FIX_CONFIGURATION;
import static com.railcab.reports.readiness.domain.ReadinessConstants.FIX_CUSTOM_FIELDS;
import static com.railcab.reports.readiness.domain.ReadinessConstants.FIX_SYSTEM_CONFIGURATION;
import static com.railcab.reports.readiness.domain.ReadinessConstants.FIX_TEMPLATE;
import static com.railcab.reports.readiness.domain.ReadinessConstants.FORMATS_CONFIGURED;
import static com.railcab.reports.readiness.domain.ReadinessConstants.PARAM_CLOUD_CONNECTION_VERIFIED;
import static com.railcab.reports.readiness.domain.ReadinessConstants.PARAM_FIELD_COUNT;
import static com.railcab.reports.readiness.domain.ReadinessConstants.PARAM_FORMAT_COUNT;
import static com.railcab.reports.readiness.domain.ReadinessConstants.PARAM_REPORT_COUNT;
import static com.railcab.reports.readiness.domain.ReadinessConstants.PARAM_TEMPLATE_COUNT;
import static com.railcab.reports.readiness.domain.ReadinessConstants.SYSTEM_CONFIGURATION_EXISTS;
import static com.railcab.reports.readiness.domain.ReadinessConstants.TEMPLATE_EXISTS;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.railcab.reports.readiness.domain.ReportsReadinessPort.SystemConfigurationFacts;

/**
 * Turns {@link ReportsReadinessFacts} into the reports checks. Pure: no I/O, no clock, no Spring.
 *
 * <p>Rules (checks are listed in this order; "the product" is the application code as {@code productName}):
 * <ul>
 * <li>{@code REPORTS_SYSTEM_CONFIGURATION_EXISTS}: PASS when the organization has a non-deleted system configuration
 * for the product, else FAIL.</li>
 * <li>{@code REPORTS_CONNECTION_TESTED}: PASS when that configuration's stored {@code databaseConnectionVerified} flag
 * is true, else FAIL (FAIL too without a configuration). The flag is the persisted result of the connection test: the
 * reports setup screen sets it when its database connection test call succeeds, resets it whenever the connection
 * details change, and it is saved with the configuration; the test endpoint itself does not write it, so the flag is
 * what the screen recorded at the last save.</li>
 * <li>{@code REPORTS_FORMATS_CONFIGURED}: PASS when the configuration lists at least one report format, else FAIL
 * (FAIL too without a configuration).</li>
 * <li>{@code REPORTS_CUSTOM_FIELDS_EXIST}: PASS when the organization's current custom field set for the product has at
 * least one field definition, else FAIL.</li>
 * <li>{@code REPORTS_TEMPLATE_EXISTS}: PASS when at least one active, non-deleted template (style or HTML) exists for
 * the product, else FAIL.</li>
 * <li>{@code REPORTS_CONFIGURATION_EXISTS}: PASS when the product's non-deleted report configuration holds at least
 * one report, else FAIL.</li>
 * </ul>
 * A check whose fact could not be read is UNKNOWN; the connection and format checks depend on the system configuration
 * fact only.
 */
public final class ReportsReadinessRules {

    private ReportsReadinessRules() {
    }

    /** @return NOT_APPLICABLE for every reports check */
    public static List<ReadinessCheck> notApplicable() {
        return List.of(SYSTEM_CONFIGURATION_EXISTS, CONNECTION_TESTED, FORMATS_CONFIGURED, CUSTOM_FIELDS_EXIST,
                TEMPLATE_EXISTS, CONFIGURATION_EXISTS).stream().map(ReadinessChecks::notApplicable).toList();
    }

    /** @return the six reports checks for a catalogue application, in the fixed order */
    public static List<ReadinessCheck> evaluate(String code, ReportsReadinessFacts facts) {
        ReadinessFact<Optional<SystemConfigurationFacts>> config = facts.systemConfiguration();
        return List.of(
                configurationExists(code, config),
                connectionTested(code, config),
                formatsConfigured(code, config),
                atLeastOne(CUSTOM_FIELDS_EXIST, FIX_CUSTOM_FIELDS, PARAM_FIELD_COUNT, code, facts.customFields()),
                atLeastOne(TEMPLATE_EXISTS, FIX_TEMPLATE, PARAM_TEMPLATE_COUNT, code, facts.templates()),
                atLeastOne(CONFIGURATION_EXISTS, FIX_CONFIGURATION, PARAM_REPORT_COUNT, code,
                        facts.reportConfigurations()));
    }

    private static ReadinessCheck configurationExists(String code,
            ReadinessFact<Optional<SystemConfigurationFacts>> config) {
        if (!config.known()) {
            return ReadinessChecks.unknown(SYSTEM_CONFIGURATION_EXISTS, FIX_SYSTEM_CONFIGURATION, code,
                    config.unknownReason());
        }
        return config.value().isPresent()
                ? ReadinessChecks.pass(SYSTEM_CONFIGURATION_EXISTS, Map.of())
                : ReadinessChecks.fail(SYSTEM_CONFIGURATION_EXISTS, FIX_SYSTEM_CONFIGURATION, code, Map.of());
    }

    private static ReadinessCheck connectionTested(String code,
            ReadinessFact<Optional<SystemConfigurationFacts>> config) {
        if (!config.known()) {
            return ReadinessChecks.unknown(CONNECTION_TESTED, FIX_SYSTEM_CONFIGURATION, code, config.unknownReason());
        }
        Optional<SystemConfigurationFacts> found = config.value();
        if (found.isEmpty()) {
            return ReadinessChecks.fail(CONNECTION_TESTED, FIX_SYSTEM_CONFIGURATION, code, Map.of());
        }
        Map<String, String> params = Map.of(PARAM_CLOUD_CONNECTION_VERIFIED,
                String.valueOf(found.get().cloudConnectionVerified()));
        return found.get().databaseConnectionVerified()
                ? ReadinessChecks.pass(CONNECTION_TESTED, params)
                : ReadinessChecks.fail(CONNECTION_TESTED, FIX_SYSTEM_CONFIGURATION, code, params);
    }

    private static ReadinessCheck formatsConfigured(String code,
            ReadinessFact<Optional<SystemConfigurationFacts>> config) {
        if (!config.known()) {
            return ReadinessChecks.unknown(FORMATS_CONFIGURED, FIX_SYSTEM_CONFIGURATION, code, config.unknownReason());
        }
        Optional<SystemConfigurationFacts> found = config.value();
        if (found.isEmpty()) {
            return ReadinessChecks.fail(FORMATS_CONFIGURED, FIX_SYSTEM_CONFIGURATION, code, Map.of());
        }
        Map<String, String> params = Map.of(PARAM_FORMAT_COUNT, String.valueOf(found.get().formatCount()));
        return found.get().formatCount() > 0
                ? ReadinessChecks.pass(FORMATS_CONFIGURED, params)
                : ReadinessChecks.fail(FORMATS_CONFIGURED, FIX_SYSTEM_CONFIGURATION, code, params);
    }

    private static ReadinessCheck atLeastOne(String id, String fixRoute, String param, String code,
            ReadinessFact<Integer> count) {
        if (!count.known()) {
            return ReadinessChecks.unknown(id, fixRoute, code, count.unknownReason());
        }
        Map<String, String> params = Map.of(param, String.valueOf(count.value()));
        return count.value() > 0
                ? ReadinessChecks.pass(id, params)
                : ReadinessChecks.fail(id, fixRoute, code, params);
    }
}
