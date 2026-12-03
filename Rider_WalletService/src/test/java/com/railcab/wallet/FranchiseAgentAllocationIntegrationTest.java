package com.railcab.wallet;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The franchise agent allocation endpoint on the real (embedded) Postgres: the agent's one central wallet is credited, the same
 * membership is never credited twice whatever the key (V14 guard), an organization's allocation stays its own, and a service
 * call without an organization is refused.
 */
class FranchiseAgentAllocationIntegrationTest extends AbstractWalletIntegrationTest {

    private static final String ALLOCATIONS = BASE + "/internal/franchise-agent-allocations";

    private static Map<String, String> body(String agent, String memberId, String amount) {
        return Map.of("userId", agent, "appCode", "MATRIMONY", "franchiseId", "franchise-1", "memberId", memberId, "amount", amount);
    }

    private BigDecimal walletBalance(String tenant, String userId) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(balance), 0) FROM ledger_account WHERE tenant_id = ? AND owner_id = ? "
                + "AND account_type = 'CUSTOMER_WALLET'", BigDecimal.class, tenant, userId);
    }

    @Test
    void creditsTheAgentsWalletOnceAndAnotherKeyForTheSameMembershipIsAStable409() {
        String agent = newUser("agent");
        String memberId = "member-" + newUser("m");
        JsonNode first = ok(call("POST", ALLOCATIONS, inDefaultTenant(service("FRANCHISE_AGENT:" + memberId)), body(agent, memberId, "4000.00")));

        assertThat(first.get("journalType").asText()).isEqualTo("FRANCHISE_AGENT_ALLOCATION");
        assertThat(wallet(agent).get("balance").path("value").asText()).isEqualTo("4000.00");

        error(call("POST", ALLOCATIONS, inDefaultTenant(service(key())), body(agent, memberId, "4000.00")), 409, "IDEMPOTENCY_CONFLICT");

        assertThat(wallet(agent).get("balance").path("value").asText()).isEqualTo("4000.00");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM journal WHERE journal_type = 'FRANCHISE_AGENT_ALLOCATION' "
                + "AND reference_id = ?", Integer.class, memberId)).isEqualTo(1);
        JsonNode again = ok(call("POST", ALLOCATIONS, inDefaultTenant(service("FRANCHISE_AGENT:" + memberId)), body(agent, memberId, "4000.00")));
        assertThat(again.get("journalId").asText()).isEqualTo(first.get("journalId").asText());
        assertThat(again.get("replayed").asBoolean()).isTrue();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM (SELECT journal_id FROM ledger_entry WHERE journal_id IN "
                + "(SELECT id FROM journal WHERE reference_id = ?) GROUP BY journal_id "
                + "HAVING SUM(CASE WHEN direction = 'DEBIT' THEN amount ELSE -amount END) <> 0) t", Integer.class, memberId))
                .as("unbalanced journals").isZero();
    }

    @Test
    void anotherOrganizationsAllocationDoesNotTouchThisOne() {
        String agent = newUser("agent");
        String memberId = "member-" + newUser("m");
        ok(call("POST", ALLOCATIONS, inDefaultTenant(service("FRANCHISE_AGENT:" + memberId)), body(agent, memberId, "300.00")));

        ok(call("POST", ALLOCATIONS, inTenant(service("FRANCHISE_AGENT:" + memberId), "org-b"), body(agent, memberId, "50.00")));

        assertThat(walletBalance("default", agent)).isEqualByComparingTo("300.00");
        assertThat(walletBalance("org-b", agent)).isEqualByComparingTo("50.00");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM journal WHERE journal_type = 'FRANCHISE_AGENT_ALLOCATION' "
                + "AND reference_id = ?", Integer.class, memberId)).isEqualTo(2);
    }

    @Test
    void refusesAServiceCallWithoutAnOrganizationAndBadInput() {
        String agent = newUser("agent");
        assertThat(call("POST", ALLOCATIONS, service(key()), body(agent, "m-x", "10")).statusCode()).isEqualTo(400);
        assertThat(call("POST", ALLOCATIONS, inDefaultTenant(service(key())), body(agent, "m-y", "0")).statusCode()).isEqualTo(400);
        assertThat(call("POST", ALLOCATIONS, inDefaultTenant(service(key())), body(agent, "m-z", "1.234")).statusCode()).isEqualTo(400);
    }

    @Test
    void theGuardIsAUniqueIndexPerOrganizationAndJournalType() {
        assertThat(jdbc.queryForObject("SELECT indexdef FROM pg_indexes WHERE indexname = 'uk_journal_franchise_agent_allocation_ref'",
                String.class)).contains("UNIQUE", "tenant_id", "journal_type", "reference_id", "FRANCHISE_AGENT_ALLOCATION");
    }
}
