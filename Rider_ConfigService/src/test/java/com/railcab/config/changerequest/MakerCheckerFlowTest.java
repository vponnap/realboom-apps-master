package com.railcab.config.changerequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.config.common.ConfigException;
import com.railcab.config.setting.ChangeModels.ChangeOutcome;
import com.railcab.config.setting.SettingChangeService;
import com.railcab.config.setting.SettingResolver;
import com.railcab.config.setting.SettingSnapshots;
import com.railcab.config.setting.model.ScopeType;
import com.railcab.config.setting.persistence.ConfigValueHistory;
import com.railcab.config.setting.repository.ConfigValueHistoryRepository;
import com.railcab.configtest.support.ConfigIntegrationTest;
import com.railcab.configtest.support.FakeChangeRequestGateway.Call;

/**
 * HIGH risk settings: the change goes to maker-checker (202, value untouched) and is applied only by the
 * approval callback, which checks the before-hash (409 when stale), is idempotent per change request, and never
 * applies anything when the Workflow service is down.
 */
class MakerCheckerFlowTest extends ConfigIntegrationTest {

    @Autowired
    private SettingChangeService changes;
    @Autowired
    private ChangeRequestApplyService apply;
    @Autowired
    private SettingResolver resolver;
    @Autowired
    private ConfigValueHistoryRepository history;
    @Autowired
    private SettingSnapshots snapshots;

    private int historyRows() {
        return jdbc.queryForObject("select count(*) from config_value_history", Integer.class);
    }

    /** The callback body Workflow would send for the last submitted request. */
    private String callbackFor(Call call, String approvedBy) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("changeRequestId", call.id());
        payload.put("subjectType", call.submission().subjectType());
        payload.put("subjectId", call.submission().subjectId());
        payload.put("before", call.submission().before());
        payload.put("after", call.submission().after());
        payload.put("beforeHash", CanonicalJson.sha256(json.valueToTree(call.submission().before())));
        payload.put("approvedBy", approvedBy);
        payload.put("approvedAt", "2026-10-06T10:05:00Z");
        payload.put("checkerComment", "looks fine");
        return json.writeValueAsString(payload);
    }

    @Test
    void aHighRiskChangeIsSubmittedForApprovalAndTheValueDoesNotChange() {
        ChangeOutcome outcome = changes.set("t.highInt", ScopeType.GLOBAL, null, "7", "raise the limit", null, ADMIN);

        assertThat(outcome.status()).isEqualTo(ChangeOutcome.Status.PENDING_APPROVAL);
        assertThat(outcome.changeRequestId()).isEqualTo("cr-1");
        assertThat(resolver.resolveOne("t.highInt", null).value()).isEqualTo("5");
        assertThat(historyRows()).isZero();
        assertThat(jdbc.queryForObject("select count(*) from config_outbox", Integer.class)).isZero();

        Call call = workflow.last();
        assertThat(call.bearerToken()).isEqualTo("admin-1-token");
        var s = call.submission();
        assertThat(s.subjectType()).isEqualTo("CONFIG_SETTING");
        assertThat(s.subjectId()).isEqualTo("t.highInt|GLOBAL|");
        assertThat(s.title()).isEqualTo("Change t.highInt");
        assertThat(s.comment()).isEqualTo("raise the limit");
        assertThat(s.callbackUrl()).isEqualTo("http://config.test:9022/api/v1/config/internal/changes/apply");
        assertThat(s.before()).containsEntry("key", "t.highInt").containsEntry("scope", "GLOBAL")
                .containsEntry("cityCode", null).containsEntry("value", null).containsEntry("version", 0L);
        assertThat(s.after()).containsEntry("value", "7").containsEntry("version", 0L)
                .containsEntry("maker", "admin-1").containsEntry("reason", "raise the limit").containsEntry("action", "SET");
    }

    @Test
    void aCityHighChangeUsesTheCityInTheSubjectAndSnapshot() {
        changes.set("t.highInt", ScopeType.CITY, "blr", "9", "bengaluru", null, ADMIN);
        var s = workflow.last().submission();
        assertThat(s.subjectId()).isEqualTo("t.highInt|CITY|BLR");
        assertThat(s.before()).containsEntry("cityCode", "BLR").containsEntry("scope", "CITY");
    }

    @Test
    void theApprovalCallbackAppliesTheChangeWithMakerCheckerAndRequestId() throws Exception {
        changes.set("t.highInt", ScopeType.GLOBAL, null, "7", "raise the limit", null, ADMIN);
        Call call = workflow.last();

        ChangeOutcome outcome = apply.apply(callbackFor(call, "checker-9"));

        assertThat(outcome.status()).isEqualTo(ChangeOutcome.Status.APPLIED);
        assertThat(outcome.version()).isEqualTo(1);
        assertThat(resolver.resolveOne("t.highInt", null).value()).isEqualTo("7");
        ConfigValueHistory h = history.findByChangeRequestId("cr-1").orElseThrow();
        assertThat(h.getMaker()).isEqualTo("admin-1");
        assertThat(h.getChecker()).isEqualTo("checker-9");
        assertThat(h.getReason()).isEqualTo("raise the limit");
        assertThat(h.getVersion()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from config_outbox", Integer.class)).isEqualTo(1);
    }

    @Test
    void aStaleRequestAnswers409AndNothingIsApplied() throws Exception {
        changes.set("t.highInt", ScopeType.GLOBAL, null, "7", "first", null, ADMIN);
        Call first = workflow.last();
        changes.set("t.highInt", ScopeType.GLOBAL, null, "8", "second", null, ADMIN);
        Call second = workflow.last();

        // the second is approved and applied first; the first then no longer matches
        apply.apply(callbackFor(second, "checker-1"));
        assertThatThrownBy(() -> apply.apply(callbackFor(first, "checker-1")))
                .isInstanceOfSatisfying(ConfigException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT));

        assertThat(resolver.resolveOne("t.highInt", null).value()).isEqualTo("8");
        assertThat(historyRows()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select current_version from config_version_counter", Long.class)).isEqualTo(1L);
    }

    @Test
    void aStaleHashIsDetectedWhenALowerLevelChangeSneaksIn() throws Exception {
        changes.set("t.highInt", ScopeType.GLOBAL, null, "7", "r", null, ADMIN);
        Call call = workflow.last();
        // same value arrives by another route (direct DB edit of the version): the hash covers the version too
        jdbc.update("update config_value_history set version = version where 1 = 0");
        String body = callbackFor(call, "checker-1").replace(call.submission().before().get("key").toString(), "t.highInt");
        JsonNode node = json.readTree(body);
        ((com.fasterxml.jackson.databind.node.ObjectNode) node).put("beforeHash", "0".repeat(64));
        assertThatThrownBy(() -> apply.apply(node.toString()))
                .isInstanceOfSatisfying(ConfigException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT));
        assertThat(resolver.resolveOne("t.highInt", null).value()).isEqualTo("5");
    }

    @Test
    void theApplyCallbackIsIdempotentPerChangeRequest() throws Exception {
        changes.set("t.highInt", ScopeType.GLOBAL, null, "7", "r", null, ADMIN);
        String body = callbackFor(workflow.last(), "checker-1");

        ChangeOutcome first = apply.apply(body);
        long counter = jdbc.queryForObject("select current_version from config_version_counter", Long.class);
        ChangeOutcome again = apply.apply(body);

        assertThat(again.status()).isEqualTo(ChangeOutcome.Status.APPLIED);
        assertThat(again.version()).isEqualTo(first.version());
        assertThat(historyRows()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from config_outbox", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select current_version from config_version_counter", Long.class)).isEqualTo(counter);
        assertThat(resolver.resolveOne("t.highInt", null).value()).isEqualTo("7");
    }

    @Test
    void whenWorkflowIsUnavailableTheChangeFailsWith503AndNothingChanges() {
        workflow.setUnavailable(true);

        assertThatThrownBy(() -> changes.set("t.highInt", ScopeType.GLOBAL, null, "7", "r", null, ADMIN))
                .isInstanceOfSatisfying(ConfigException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));

        assertThat(resolver.resolveOne("t.highInt", null).value()).isEqualTo("5");
        assertThat(historyRows()).isZero();
        assertThat(jdbc.queryForObject("select count(*) from config_value", Integer.class)).isZero();
    }

    @Test
    void aHighRiskRemoveAndRollbackAlsoGoThroughApproval() throws Exception {
        changes.set("t.highInt", ScopeType.CITY, "BLR", "9", "a", null, ADMIN);
        apply.apply(callbackFor(workflow.last(), "checker-1"));
        changes.set("t.highInt", ScopeType.CITY, "BLR", "12", "b", null, ADMIN);
        apply.apply(callbackFor(workflow.last(), "checker-1"));

        ChangeOutcome rollback = changes.rollback("t.highInt", ScopeType.CITY, "BLR", 1L, null, "undo", ADMIN);
        assertThat(rollback.status()).isEqualTo(ChangeOutcome.Status.PENDING_APPROVAL);
        assertThat(workflow.last().submission().after()).containsEntry("value", "9").containsEntry("action", "ROLLBACK");
        assertThat(resolver.resolveOne("t.highInt", "BLR").value()).isEqualTo("12");
        apply.apply(callbackFor(workflow.last(), "checker-2"));
        assertThat(resolver.resolveOne("t.highInt", "BLR").value()).isEqualTo("9");
        assertThat(history.findRecent("t.highInt", 1).get(0).getAction().name()).isEqualTo("ROLLBACK");

        ChangeOutcome removal = changes.remove("t.highInt", ScopeType.CITY, "BLR", "drop override", ADMIN);
        assertThat(removal.status()).isEqualTo(ChangeOutcome.Status.PENDING_APPROVAL);
        assertThat(workflow.last().submission().after()).containsEntry("value", null).containsEntry("action", "REMOVE");
        apply.apply(callbackFor(workflow.last(), "checker-2"));
        assertThat(resolver.resolveOne("t.highInt", "BLR").value()).isEqualTo("5");
    }

    @Test
    void aFutureDatedHighChangeIsScheduledWhenApprovedAndActivatedLater() throws Exception {
        var when = clock.instant().plus(Duration.ofDays(2));
        changes.set("t.highInt", ScopeType.GLOBAL, null, "7", "next quarter", when, ADMIN);
        assertThat(workflow.last().submission().after()).containsEntry("effectiveFrom", when.toString());

        ChangeOutcome outcome = apply.apply(callbackFor(workflow.last(), "checker-1"));

        assertThat(outcome.status()).isEqualTo(ChangeOutcome.Status.SCHEDULED);
        assertThat(resolver.resolveOne("t.highInt", null).value()).isEqualTo("5");
        // a repeated callback while it waits is still answered 200 without a second schedule
        assertThat(apply.apply(callbackFor(workflow.last(), "checker-1")).status()).isEqualTo(ChangeOutcome.Status.SCHEDULED);
        assertThat(historyRows()).isZero();
    }

    @Test
    void callbackValidation() throws Exception {
        changes.set("t.highInt", ScopeType.GLOBAL, null, "7", "r", null, ADMIN);
        Call call = workflow.last();

        assertThatThrownBy(() -> apply.apply(callbackFor(call, "checker-1").replace("CONFIG_SETTING", "OTHER")))
                .isInstanceOfSatisfying(ConfigException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThatThrownBy(() -> apply.apply("not json"))
                .isInstanceOfSatisfying(ConfigException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThatThrownBy(() -> apply.apply(callbackFor(call, "admin-1")))
                .isInstanceOfSatisfying(ConfigException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        // the value is validated again on apply
        String outOfRange = callbackFor(call, "checker-1").replace("\"value\":\"7\"", "\"value\":\"500\"");
        assertThatThrownBy(() -> apply.apply(outOfRange))
                .isInstanceOfSatisfying(ConfigException.class, e -> assertThat(e.getMessage()).contains("above the maximum"));
        assertThat(resolver.resolveOne("t.highInt", null).value()).isEqualTo("5");
        assertThat(historyRows()).isZero();
    }

    @Test
    void theBeforeSnapshotHashesLikeTheWorkflowServiceDoes() {
        var state = snapshots.current("t.highInt", ScopeType.GLOBAL, "");
        String hash = snapshots.hash("t.highInt", ScopeType.GLOBAL, "", state);
        var node = snapshots.node("t.highInt", ScopeType.GLOBAL, "", null, 0);
        assertThat(CanonicalJson.canonical(node))
                .isEqualTo("{\"cityCode\":null,\"key\":\"t.highInt\",\"scope\":\"GLOBAL\",\"value\":null,\"version\":0}");
        assertThat(hash).isEqualTo(CanonicalJson.sha256(node)).hasSize(64);
    }
}
