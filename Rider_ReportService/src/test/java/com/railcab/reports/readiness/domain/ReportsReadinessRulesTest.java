package com.railcab.reports.readiness.domain;

import static com.railcab.reports.readiness.domain.ReadinessConstants.CONFIGURATION_EXISTS;
import static com.railcab.reports.readiness.domain.ReadinessConstants.CONNECTION_TESTED;
import static com.railcab.reports.readiness.domain.ReadinessConstants.CUSTOM_FIELDS_EXIST;
import static com.railcab.reports.readiness.domain.ReadinessConstants.FORMATS_CONFIGURED;
import static com.railcab.reports.readiness.domain.ReadinessConstants.PARAM_CLOUD_CONNECTION_VERIFIED;
import static com.railcab.reports.readiness.domain.ReadinessConstants.PARAM_FIELD_COUNT;
import static com.railcab.reports.readiness.domain.ReadinessConstants.PARAM_FORMAT_COUNT;
import static com.railcab.reports.readiness.domain.ReadinessConstants.PARAM_REASON;
import static com.railcab.reports.readiness.domain.ReadinessConstants.PARAM_REPORT_COUNT;
import static com.railcab.reports.readiness.domain.ReadinessConstants.PARAM_TEMPLATE_COUNT;
import static com.railcab.reports.readiness.domain.ReadinessConstants.REASON_BUSY;
import static com.railcab.reports.readiness.domain.ReadinessConstants.REASON_ERROR;
import static com.railcab.reports.readiness.domain.ReadinessConstants.REASON_TIMEOUT;
import static com.railcab.reports.readiness.domain.ReadinessConstants.SYSTEM_CONFIGURATION_EXISTS;
import static com.railcab.reports.readiness.domain.ReadinessConstants.TEMPLATE_EXISTS;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.railcab.reports.readiness.domain.ReportsReadinessPort.SystemConfigurationFacts;

/** Every reports check's PASS / FAIL / UNKNOWN rule, decided from facts only (no I/O). */
class ReportsReadinessRulesTest {

    private static final String CODE = "FOOD_DELIVER_APP";
    private static final String SYSTEM_ROUTE = "/reports/csearch/SYSTEM_CONFIGURATION?application=" + CODE;

    private static ReportsReadinessFacts facts(ReadinessFact<Optional<SystemConfigurationFacts>> config,
            ReadinessFact<Integer> fields, ReadinessFact<Integer> templates, ReadinessFact<Integer> reports) {
        return new ReportsReadinessFacts(config, fields, templates, reports);
    }

    private static ReadinessFact<Optional<SystemConfigurationFacts>> config(boolean tested, int formats) {
        return ReadinessFact.of(Optional.of(new SystemConfigurationFacts(tested, false, formats)));
    }

    private static ReadinessCheck check(List<ReadinessCheck> checks, String id) {
        return checks.stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void sixChecksInAFixedOrder() {
        assertThat(ReportsReadinessRules.evaluate(CODE, facts(config(true, 1), ReadinessFact.of(1),
                ReadinessFact.of(1), ReadinessFact.of(1)))).extracting(ReadinessCheck::id).containsExactly(
                        SYSTEM_CONFIGURATION_EXISTS, CONNECTION_TESTED, FORMATS_CONFIGURED, CUSTOM_FIELDS_EXIST,
                        TEMPLATE_EXISTS, CONFIGURATION_EXISTS);
    }

    @Test
    void fullyConfiguredProductPassesEveryCheckWithoutFixPaths() {
        List<ReadinessCheck> checks = ReportsReadinessRules.evaluate(CODE, facts(config(true, 2), ReadinessFact.of(4),
                ReadinessFact.of(3), ReadinessFact.of(5)));
        assertThat(checks).allSatisfy(c -> {
            assertThat(c.status()).isEqualTo(ReadinessStatus.PASS);
            assertThat(c.fixPath()).isNull();
            assertThat(c.messageKey()).startsWith("readiness.reports.").endsWith(".pass");
        });
        assertThat(check(checks, SYSTEM_CONFIGURATION_EXISTS).messageKey())
                .isEqualTo("readiness.reports.systemConfigurationExists.pass");
        assertThat(check(checks, CONNECTION_TESTED).params()).containsEntry(PARAM_CLOUD_CONNECTION_VERIFIED, "false");
        assertThat(check(checks, FORMATS_CONFIGURED).params()).isEqualTo(Map.of(PARAM_FORMAT_COUNT, "2"));
        assertThat(check(checks, CUSTOM_FIELDS_EXIST).params()).isEqualTo(Map.of(PARAM_FIELD_COUNT, "4"));
        assertThat(check(checks, TEMPLATE_EXISTS).params()).isEqualTo(Map.of(PARAM_TEMPLATE_COUNT, "3"));
        assertThat(check(checks, CONFIGURATION_EXISTS).params()).isEqualTo(Map.of(PARAM_REPORT_COUNT, "5"));
    }

    @Test
    void nothingConfiguredFailsEveryCheckWithItsFixPath() {
        List<ReadinessCheck> checks = ReportsReadinessRules.evaluate(CODE, facts(ReadinessFact.of(Optional.empty()),
                ReadinessFact.of(0), ReadinessFact.of(0), ReadinessFact.of(0)));
        assertThat(checks).allSatisfy(c -> assertThat(c.status()).isEqualTo(ReadinessStatus.FAIL));
        assertThat(check(checks, SYSTEM_CONFIGURATION_EXISTS).fixPath()).isEqualTo(SYSTEM_ROUTE);
        assertThat(check(checks, CONNECTION_TESTED).fixPath()).isEqualTo(SYSTEM_ROUTE);
        assertThat(check(checks, FORMATS_CONFIGURED).fixPath()).isEqualTo(SYSTEM_ROUTE);
        assertThat(check(checks, CUSTOM_FIELDS_EXIST).fixPath())
                .isEqualTo("/reports/csearch/REPORTS_CUSTOM_FIELDS?application=" + CODE);
        assertThat(check(checks, TEMPLATE_EXISTS).fixPath())
                .isEqualTo("/reports/csearch/REPORTS_TEMPLATE?application=" + CODE);
        assertThat(check(checks, CONFIGURATION_EXISTS).fixPath())
                .isEqualTo("/reports/csearch/REPORTS_CONFIGURATION?application=" + CODE);
        assertThat(check(checks, TEMPLATE_EXISTS).messageKey()).isEqualTo("readiness.reports.templateExists.fail");
        assertThat(check(checks, CONNECTION_TESTED).params()).isEmpty();
    }

    @Test
    void untestedConnectionFails() {
        List<ReadinessCheck> checks = ReportsReadinessRules.evaluate(CODE, facts(config(false, 1), ReadinessFact.of(1),
                ReadinessFact.of(1), ReadinessFact.of(1)));
        assertThat(check(checks, SYSTEM_CONFIGURATION_EXISTS).status()).isEqualTo(ReadinessStatus.PASS);
        ReadinessCheck connection = check(checks, CONNECTION_TESTED);
        assertThat(connection.status()).isEqualTo(ReadinessStatus.FAIL);
        assertThat(connection.messageKey()).isEqualTo("readiness.reports.connectionTested.fail");
        assertThat(connection.fixPath()).isEqualTo(SYSTEM_ROUTE);
    }

    @Test
    void noReportFormatFails() {
        ReadinessCheck formats = check(ReportsReadinessRules.evaluate(CODE, facts(config(true, 0), ReadinessFact.of(1),
                ReadinessFact.of(1), ReadinessFact.of(1))), FORMATS_CONFIGURED);
        assertThat(formats.status()).isEqualTo(ReadinessStatus.FAIL);
        assertThat(formats.params()).isEqualTo(Map.of(PARAM_FORMAT_COUNT, "0"));
    }

    @Test
    void unreadableSystemConfigurationMakesOnlyItsThreeChecksUnknown() {
        List<ReadinessCheck> checks = ReportsReadinessRules.evaluate(CODE, facts(ReadinessFact.unknown(REASON_TIMEOUT),
                ReadinessFact.of(1), ReadinessFact.of(1), ReadinessFact.of(1)));
        for (String id : List.of(SYSTEM_CONFIGURATION_EXISTS, CONNECTION_TESTED, FORMATS_CONFIGURED)) {
            ReadinessCheck c = check(checks, id);
            assertThat(c.status()).as(id).isEqualTo(ReadinessStatus.UNKNOWN);
            assertThat(c.params()).isEqualTo(Map.of(PARAM_REASON, REASON_TIMEOUT));
            assertThat(c.fixPath()).isEqualTo(SYSTEM_ROUTE);
        }
        assertThat(check(checks, CONNECTION_TESTED).messageKey()).isEqualTo("readiness.reports.connectionTested.unknown");
        assertThat(check(checks, CUSTOM_FIELDS_EXIST).status()).isEqualTo(ReadinessStatus.PASS);
        assertThat(check(checks, TEMPLATE_EXISTS).status()).isEqualTo(ReadinessStatus.PASS);
        assertThat(check(checks, CONFIGURATION_EXISTS).status()).isEqualTo(ReadinessStatus.PASS);
    }

    @Test
    void eachUnreadableCountMakesOnlyItsOwnCheckUnknown() {
        List<ReadinessCheck> checks = ReportsReadinessRules.evaluate(CODE, facts(config(true, 1),
                ReadinessFact.unknown(REASON_ERROR), ReadinessFact.unknown(REASON_BUSY),
                ReadinessFact.unknown(REASON_TIMEOUT)));
        assertThat(check(checks, CUSTOM_FIELDS_EXIST).params()).containsEntry(PARAM_REASON, REASON_ERROR);
        assertThat(check(checks, TEMPLATE_EXISTS).params()).containsEntry(PARAM_REASON, REASON_BUSY);
        assertThat(check(checks, CONFIGURATION_EXISTS).params()).containsEntry(PARAM_REASON, REASON_TIMEOUT);
        assertThat(check(checks, CONFIGURATION_EXISTS).status()).isEqualTo(ReadinessStatus.UNKNOWN);
        assertThat(check(checks, CONFIGURATION_EXISTS).fixPath())
                .isEqualTo("/reports/csearch/REPORTS_CONFIGURATION?application=" + CODE);
        assertThat(check(checks, SYSTEM_CONFIGURATION_EXISTS).status()).isEqualTo(ReadinessStatus.PASS);
    }

    @Test
    void notApplicableCoversEveryCheckWithoutFixPath() {
        assertThat(ReportsReadinessRules.notApplicable()).hasSize(6).allSatisfy(c -> {
            assertThat(c.status()).isEqualTo(ReadinessStatus.NOT_APPLICABLE);
            assertThat(c.fixPath()).isNull();
            assertThat(c.params()).isEmpty();
            assertThat(c.messageKey()).endsWith(".not_applicable");
        });
    }

    @Test
    void messageKeysAndFixPathsFollowTheContractLayout() {
        assertThat(ReadinessChecks.messageKey(CUSTOM_FIELDS_EXIST, ReadinessStatus.WARN))
                .isEqualTo("readiness.reports.customFieldsExist.warn");
        assertThat(ReadinessChecks.messageKey("OTHER_CHECK", ReadinessStatus.PASS))
                .isEqualTo("readiness.reports.otherCheck.pass");
        assertThat(ReadinessChecks.fixPath("/x", "ECOMMERCE_APP")).isEqualTo("/x?application=ECOMMERCE_APP");
    }

    @Test
    void checksReportsAndFactsAreSafeValues() {
        assertThat(new ReadinessCheck("X", ReadinessStatus.PASS, "k", null, null).params()).isEmpty();
        assertThat(new ReadinessReport("reports", CODE, "org", Instant.EPOCH, null).checks()).isEmpty();
        assertThat(ReadinessFact.of(1).known()).isTrue();
        assertThat(ReadinessFact.unknown(REASON_ERROR).known()).isFalse();
    }
}
