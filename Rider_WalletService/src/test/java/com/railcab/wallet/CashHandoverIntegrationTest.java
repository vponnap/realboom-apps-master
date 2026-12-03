package com.railcab.wallet;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A staff member takes cash from a customer, asks to hand it over (never more than they hold), and an administrator
 * confirms or rejects, over HTTP on a real PostgreSQL.
 */
class CashHandoverIntegrationTest extends AbstractWalletIntegrationTest {

    private JsonNode takeCash(String agent, String customer, String amount) {
        return ok(call("POST", BASE + "/agent/loads", bearer(agentToken(agent), key()),
                Map.of("customerUserId", customer, "amount", amount, "appCode", "MATRIMONY", "fundingSource", "CASH_FROM_CUSTOMER")));
    }

    private JsonNode mine(String agent) {
        return ok(call("GET", BASE + "/agent/cash-handovers", bearer(agentToken(agent)), null));
    }

    private HttpHandoverResponse request(String agent, String key, String amount) {
        return new HttpHandoverResponse(call("POST", BASE + "/agent/cash-handovers", bearer(agentToken(agent), key),
                Map.of("amount", amount, "note", "at head office")));
    }

    private record HttpHandoverResponse(java.net.http.HttpResponse<String> response) {
    }

    @Test
    void anAgentHandsCashOverAndAnAdministratorConfirmsIt() {
        String agent = newUser("agent");
        String customer = newUser("cust");
        takeCash(agent, customer, "800");

        JsonNode summary = mine(agent);
        assertThat(summary.get("cashInHand").path("value").asText()).isEqualTo("800.00");
        assertThat(summary.get("available").path("value").asText()).isEqualTo("800.00");

        // ask to hand over 500; the same key again is the same request
        String requestKey = key();
        JsonNode first = ok(request(agent, requestKey, "500").response());
        JsonNode again = ok(request(agent, requestKey, "500").response());
        assertThat(first.get("status").asText()).isEqualTo("PENDING");
        assertThat(again.get("id").asText()).isEqualTo(first.get("id").asText());

        // what is waiting counts against what they may still ask for
        assertThat(mine(agent).get("available").path("value").asText()).isEqualTo("300.00");
        error(request(agent, key(), "400").response(), 400, "VALIDATION_ERROR");

        // the administrator sees it, confirms it, and the agent's cash goes down by that amount
        JsonNode pending = ok(call("GET", BASE + "/admin/cash-handovers", bearer(adminToken()), null));
        assertThat(pending.findValuesAsText("id")).contains(first.get("id").asText());
        JsonNode confirmed = ok(call("POST", BASE + "/admin/cash-handovers/" + first.get("id").asText() + "/confirm", bearer(adminToken()),
                Map.of("appCode", "MATRIMONY", "note", "received at HQ")));
        assertThat(confirmed.get("status").asText()).isEqualTo("CONFIRMED");
        assertThat(confirmed.get("journalId").asText()).isNotBlank();
        JsonNode after = mine(agent);
        assertThat(after.get("cashInHand").path("value").asText()).isEqualTo("300.00");
        assertThat(after.get("pending").path("value").asText()).isEqualTo("0.00");

        // a decided request cannot be decided again
        error(call("POST", BASE + "/admin/cash-handovers/" + first.get("id").asText() + "/confirm", bearer(adminToken()),
                Map.of("appCode", "MATRIMONY")), 400, "VALIDATION_ERROR");
    }

    @Test
    void aRejectedRequestLeavesTheCashWhereItWasAndOnlyTheOwnerCanCancel() {
        String agent = newUser("agent");
        String other = newUser("other");
        takeCash(agent, newUser("cust"), "200");

        JsonNode asked = ok(request(agent, key(), "150").response());
        error(call("POST", BASE + "/agent/cash-handovers/" + asked.get("id").asText() + "/cancel", bearer(agentToken(other)), null),
                404, "NOT_FOUND");

        JsonNode rejected = ok(call("POST", BASE + "/admin/cash-handovers/" + asked.get("id").asText() + "/reject", bearer(adminToken()),
                Map.of("reason", "count did not match")));
        assertThat(rejected.get("status").asText()).isEqualTo("REJECTED");
        assertThat(mine(agent).get("cashInHand").path("value").asText()).isEqualTo("200.00");

        JsonNode second = ok(request(agent, key(), "50").response());
        JsonNode cancelled = ok(call("POST", BASE + "/agent/cash-handovers/" + second.get("id").asText() + "/cancel", bearer(agentToken(agent)), null));
        assertThat(cancelled.get("status").asText()).isEqualTo("CANCELLED");
        assertThat(mine(agent).get("available").path("value").asText()).isEqualTo("200.00");
    }
}
