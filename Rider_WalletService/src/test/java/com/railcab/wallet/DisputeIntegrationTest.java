package com.railcab.wallet;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.wallet.domain.model.Dispute;
import com.railcab.wallet.domain.model.DisputeStatus;
import com.railcab.wallet.domain.port.DisputeRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Disputes over HTTP on a real PostgreSQL: reverse, write off cash, reject, four-eyes, and private to the organization. */
class DisputeIntegrationTest extends AbstractWalletIntegrationTest {

    @Autowired
    private DisputeRepository repository;

    private static final String OTHER_ADMIN_ROLE = "ADMIN";

    private String raise(String journalId, String subject, String reason) {
        Map<String, Object> body = new java.util.HashMap<>();
        if (journalId != null) body.put("journalId", journalId);
        if (subject != null) body.put("subjectUserId", subject);
        body.put("reason", reason);
        return ok(call("POST", BASE + "/admin/disputes", bearer(adminToken(), key()), body)).get("id").asText();
    }

    private String secondAdmin() {
        return token(newUser("admin2"), java.util.List.of(), OTHER_ADMIN_ROLE);
    }

    private JsonNode resolve(String token, String id, Map<String, Object> body) {
        return ok(call("POST", BASE + "/admin/disputes/" + id + "/resolution", bearer(token), body));
    }

    @Test
    void aDisputedPostingIsReversedByADifferentAdministrator() {
        JsonNode journal = grant(newUser("cust"), "MATRIMONY", "30");
        String id = raise(journal.get("journalId").asText(), null, "granted by mistake");

        // the person who raised it cannot reverse
        error(call("POST", BASE + "/admin/disputes/" + id + "/resolution", bearer(adminToken()),
                Map.of("outcome", "REVERSED", "note", "mine")), 409, "FOUR_EYES_REQUIRED");

        JsonNode done = resolve(secondAdmin(), id, Map.of("outcome", "REVERSED", "note", "agreed"));
        assertThat(done.get("status").asText()).isEqualTo("RESOLVED");
        assertThat(done.get("resolutionJournalId").asText()).isNotBlank();
        error(call("POST", BASE + "/admin/disputes/" + id + "/resolution", bearer(secondAdmin()),
                Map.of("outcome", "REJECTED", "note", "again")), 400, "VALIDATION_ERROR");
    }

    @Test
    void lostCashIsWrittenOffButNeverMoreThanTheStaffMemberHolds() {
        String agent = newUser("agent");
        String customer = newUser("cust");
        ok(call("POST", BASE + "/agent/loads", bearer(agentToken(agent), key()),
                Map.of("customerUserId", customer, "amount", "200", "appCode", "MATRIMONY", "fundingSource", "CASH_FROM_CUSTOMER")));
        String id = raise(null, agent, "cash lost in transit");
        String approver = secondAdmin();

        error(call("POST", BASE + "/admin/disputes/" + id + "/resolution", bearer(approver),
                Map.of("outcome", "WRITTEN_OFF", "note", "too much", "appCode", "MATRIMONY", "amount", "500")), 409, "INSUFFICIENT_BALANCE");
        assertThat(ok(call("GET", BASE + "/admin/disputes?status=OPEN", bearer(adminToken()), null)).findValuesAsText("id")).contains(id);

        JsonNode done = resolve(approver, id, Map.of("outcome", "WRITTEN_OFF", "note", "accepted", "appCode", "MATRIMONY", "amount", "120"));
        assertThat(done.get("outcome").asText()).isEqualTo("WRITTEN_OFF");
        JsonNode mine = ok(call("GET", BASE + "/agent/cash-handovers", bearer(agentToken(agent)), null));
        assertThat(mine.get("cashInHand").path("value").asText()).isEqualTo("80.00");
    }

    @Test
    void aDisputeCanBeRejectedByTheSamePersonAndRaisingTwiceIsOneDispute() {
        String key = key();
        String first = ok(call("POST", BASE + "/admin/disputes", bearer(adminToken(), key), Map.of("subjectUserId", "u-1", "reason", "why"))).get("id").asText();
        String again = ok(call("POST", BASE + "/admin/disputes", bearer(adminToken(), key), Map.of("subjectUserId", "u-1", "reason", "why"))).get("id").asText();
        assertThat(again).isEqualTo(first);
        assertThat(resolve(adminToken(), first, Map.of("outcome", "REJECTED", "note", "not valid")).get("outcome").asText()).isEqualTo("REJECTED");
    }

    @Test
    void aDisputeNeedsAPostingOrAPerson() {
        error(call("POST", BASE + "/admin/disputes", bearer(adminToken(), key()), Map.of("reason", "x")), 400, "VALIDATION_ERROR");
    }

    @Test
    void anotherOrganizationDoesNotSeeTheDispute() {
        Dispute dispute = new Dispute(UUID.randomUUID(), "org-a", null, "u1", null, "r", DisputeStatus.OPEN, null, null, "admin",
                clock.instant(), "k-" + UUID.randomUUID(), null, null, null);
        assertThat(repository.insert(dispute)).isTrue();
        assertThat(repository.list("org-a", null, 10)).hasSize(1);
        assertThat(repository.list("org-b", null, 10)).isEmpty();
        assertThat(repository.findById("org-b", dispute.id())).isEmpty();
    }
}
