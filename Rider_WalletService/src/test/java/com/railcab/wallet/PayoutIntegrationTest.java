package com.railcab.wallet;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.wallet.domain.port.ApprovalWorkflow;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Agent and franchise payouts on the real (embedded) Postgres (docs/FRANCHISE_PLAN.md step 9): V20, settled balance only, double
 * submit, the approval callback, paid and returned, the franchise claim, and organizations kept apart.
 */
class PayoutIntegrationTest extends AbstractWalletIntegrationTest {

    private static final String SALES = BASE + "/internal/sales";

    @BeforeEach
    void approvalProcess() {
        when(approvalWorkflow.submit(any(), anyString())).thenReturn(new ApprovalWorkflow.Submitted("cr-" + newUser("x"), "PENDING"));
    }

    /** A user token in an organization, with the franchises the person is active in. */
    private static String tokenIn(String userId, String tenant, List<String> franchiseIds, String... roles) {
        var builder = Jwts.builder().subject(userId).claim("roles", List.of(roles)).claim("tenantId", tenant)
                .expiration(new Date(System.currentTimeMillis() + 600_000));
        if (franchiseIds != null) {
            builder.claim("franchiseIds", franchiseIds);
        }
        return builder.signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
    }

    /** An offline sale (settled at once) crediting the agent's and the franchise's earnings. */
    private void earn(String tenant, String agent, String agentAmount, String franchise, String franchiseAmount) {
        BigDecimal gross = new BigDecimal(agentAmount).add(new BigDecimal(franchiseAmount));
        ok(call("POST", SALES, inTenant(service(key()), tenant), Map.of("appCode", "BESTRIDE", "requestType", "RIDE_COMPLETED",
                "eventId", "e-" + newUser("p"), "gross", gross.toPlainString(), "source", "OFFLINE", "payerUserId", "ops-1",
                "shares", List.of(Map.of("partyType", "AGENT", "partyId", agent, "amount", agentAmount),
                        Map.of("partyType", "FRANCHISE", "partyId", franchise, "amount", franchiseAmount)))));
    }

    private BigDecimal balance(String tenant, String accountType, String ownerId) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(balance), 0) FROM ledger_account WHERE tenant_id = ? AND account_type = ? "
                + "AND owner_id = ?", BigDecimal.class, tenant, accountType, ownerId);
    }

    private Map<String, String> as(String token, String idempotencyKey) {
        return bearer(token, idempotencyKey);
    }

    private String approval(String approvedBy) throws Exception {
        ArgumentCaptor<ApprovalWorkflow.Submission> sent = ArgumentCaptor.forClass(ApprovalWorkflow.Submission.class);
        verify(approvalWorkflow, atLeastOnce()).submit(sent.capture(), anyString());
        Map<String, Object> body = new HashMap<>();
        body.put("changeRequestId", "cr-1");
        body.put("approvedBy", approvedBy);
        body.put("after", sent.getValue().after());
        return mapper.writeValueAsString(body);
    }

    @Test
    void anAgentPayoutIsApprovedPaidAndReturned() throws Exception {
        String tenant = "org-po-" + newUser("t");
        String agent = newUser("agent");
        earn(tenant, agent, "100.00", newUser("fr"), "1.00");
        String agentToken = tokenIn(agent, tenant, null, "AGENT");
        String payoutKey = key();
        Map<String, Object> body = Map.of("appCode", "BESTRIDE", "amount", "60.00", "note", "October");

        JsonNode asked = ok(call("POST", BASE + "/me/payouts", as(agentToken, payoutKey), body));
        JsonNode again = ok(call("POST", BASE + "/me/payouts", as(agentToken, payoutKey), body));

        assertThat(asked.get("status").asText()).isEqualTo("PENDING_APPROVAL");
        assertThat(again.get("payoutId").asText()).as("a double submit is the same payout").isEqualTo(asked.get("payoutId").asText());
        error(call("POST", BASE + "/me/payouts", as(agentToken, key()), Map.of("appCode", "BESTRIDE", "amount", "40.01")),
                409, "INSUFFICIENT_BALANCE");
        JsonNode balance = ok(call("GET", BASE + "/me/payouts/balance", bearer(agentToken), null));
        assertThat(balance.get("available").path("value").decimalValue()).isEqualByComparingTo("40.00");

        ok(call("POST", BASE + "/internal/payouts/approvals/apply", service(), approval("checker-1")));
        String payoutId = asked.get("payoutId").asText();
        String adminToken = tokenIn("admin-po", tenant, null, "ADMIN");
        JsonNode approved = ok(call("GET", BASE + "/admin/payouts/" + payoutId, bearer(adminToken), null));
        assertThat(approved.get("status").asText()).isEqualTo("APPROVED");
        assertThat(balance(tenant, "AGENT_EARNINGS", agent)).isEqualByComparingTo("40.00");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM journal WHERE tenant_id = ? AND journal_type = 'EARNINGS_PAYOUT' "
                + "AND reference_id = ?", Integer.class, tenant, payoutId)).isEqualTo(1);
        ok(call("POST", BASE + "/internal/payouts/approvals/apply", service(), approval("checker-1")));
        assertThat(balance(tenant, "AGENT_EARNINGS", agent)).as("approved once").isEqualByComparingTo("40.00");

        JsonNode paid = ok(call("PUT", BASE + "/admin/payouts/" + payoutId + "/paid", bearer(adminToken), Map.of("bankReference", "UTR-9")));
        assertThat(paid.get("status").asText()).isEqualTo("PAID");
        JsonNode returned = ok(call("PUT", BASE + "/admin/payouts/" + payoutId + "/returned", as(adminToken, key()),
                Map.of("reason", "account closed")));
        assertThat(returned.get("status").asText()).isEqualTo("RETURNED");
        assertThat(balance(tenant, "AGENT_EARNINGS", agent)).isEqualByComparingTo("100.00");

        JsonNode mine = ok(call("GET", BASE + "/me/payouts", bearer(agentToken), null));
        assertThat(mine.get("totalElements").asLong()).isEqualTo(1);
    }

    @Test
    void theMakerCanNotApproveTheirOwnPayout() throws Exception {
        String tenant = "org-po-" + newUser("t");
        String agent = newUser("agent");
        earn(tenant, agent, "50.00", newUser("fr"), "1.00");
        ok(call("POST", BASE + "/me/payouts", as(tokenIn(agent, tenant, null, "AGENT"), key()), Map.of("appCode", "BESTRIDE",
                "amount", "10.00")));

        error(call("POST", BASE + "/internal/payouts/approvals/apply", service(), approval(agent)), 409, "FOUR_EYES_REQUIRED");
        assertThat(balance(tenant, "AGENT_EARNINGS", agent)).isEqualByComparingTo("50.00");
    }

    @Test
    void aFranchisePayoutNeedsTheFranchiseInTheToken() {
        String tenant = "org-po-" + newUser("t");
        String franchise = newUser("fr");
        String owner = newUser("owner");
        earn(tenant, newUser("agent"), "1.00", franchise, "500.00");
        String path = BASE + "/me/franchises/" + franchise + "/payouts";

        error(call("POST", path, as(tokenIn(owner, tenant, List.of("someone-else"), "FRANCHISE_OWNER"), key()),
                Map.of("appCode", "BESTRIDE", "amount", "10.00")), 403, "FORBIDDEN");
        JsonNode payout = ok(call("POST", path, as(tokenIn(owner, tenant, List.of(franchise), "FRANCHISE_OWNER"), key()),
                Map.of("appCode", "BESTRIDE", "amount", "200.00")));

        assertThat(payout.get("ownerType").asText()).isEqualTo("FRANCHISE");
        assertThat(payout.get("accountType").asText()).isEqualTo("FRANCHISE_EARNINGS");
        JsonNode balance = ok(call("GET", path + "/balance", bearer(tokenIn(owner, tenant, List.of(franchise), "FRANCHISE_OWNER")), null));
        assertThat(balance.get("available").path("value").decimalValue()).isEqualByComparingTo("300.00");
        assertThat(ok(call("GET", path, bearer(tokenIn(owner, tenant, List.of(franchise), "FRANCHISE_OWNER")), null))
                .get("totalElements").asLong()).isEqualTo(1);
    }

    @Test
    void staffSeeAndChangeOnlyTheirOwnOrganizationsPayouts() {
        String tenant = "org-po-" + newUser("t");
        String agent = newUser("agent");
        earn(tenant, agent, "30.00", newUser("fr"), "1.00");
        String payoutId = ok(call("POST", BASE + "/me/payouts", as(tokenIn(agent, tenant, null, "AGENT"), key()),
                Map.of("appCode", "BESTRIDE", "amount", "30.00"))).get("payoutId").asText();
        String otherAdmin = tokenIn("admin-x", "org-elsewhere", null, "ADMIN");
        String admin = tokenIn("admin-y", tenant, null, "ADMIN");

        error(call("GET", BASE + "/admin/payouts/" + payoutId, bearer(otherAdmin), null), 404, "NOT_FOUND");
        error(call("PUT", BASE + "/admin/payouts/" + payoutId + "/rejection", bearer(otherAdmin), Map.of("reason", "x")), 404, "NOT_FOUND");
        assertThat(ok(call("GET", BASE + "/admin/payouts?ownerId=" + agent, bearer(otherAdmin), null)).get("totalElements").asLong())
                .isZero();
        assertThat(ok(call("GET", BASE + "/admin/payouts?status=PENDING_APPROVAL&ownerType=AGENT&ownerId=" + agent, bearer(admin), null))
                .get("totalElements").asLong()).isEqualTo(1);

        JsonNode rejected = ok(call("PUT", BASE + "/admin/payouts/" + payoutId + "/rejection", bearer(admin), Map.of("reason", "refused")));
        assertThat(rejected.get("status").asText()).isEqualTo("REJECTED");
        error(call("PUT", BASE + "/admin/payouts/" + payoutId + "/paid", bearer(admin), Map.of("bankReference", "UTR")), 409, "PAYOUT_STATE");
        assertThat(call("POST", BASE + "/me/payouts", service(key()), Map.of("appCode", "BESTRIDE", "amount", "1.00")).statusCode())
                .as("payouts are for signed-in people").isIn(401, 403);
    }
}
