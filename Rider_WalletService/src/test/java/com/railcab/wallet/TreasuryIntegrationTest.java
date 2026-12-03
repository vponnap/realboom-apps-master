package com.railcab.wallet;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.port.TreasuryRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The issuing budget over HTTP on a real PostgreSQL: opt-in, spent by grants, never overdrawn, private to the organization. */
class TreasuryIntegrationTest extends AbstractWalletIntegrationTest {

    @Autowired
    private TreasuryRepository repository;

    /** The database is shared with other tests: an app left with a budget would limit their grants. */
    @org.junit.jupiter.api.AfterEach
    void removeBudgets() {
        jdbc.update("DELETE FROM wallet_treasury");
        jdbc.update("DELETE FROM wallet_treasury_entry");
    }

    private JsonNode allocate(String app, String amount, String direction) {
        return ok(call("POST", BASE + "/admin/treasury/allocations", bearer(adminToken(), key()),
                Map.of("appCode", app, "amount", amount, "direction", direction, "note", "yearly budget")));
    }

    private String balance(JsonNode view, String app) {
        for (JsonNode b : view.get("budgets")) {
            if (app.equals(b.get("appCode").asText())) {
                return b.get("balance").path("value").asText();
            }
        }
        return null;
    }

    @Test
    void anAppWithoutABudgetIsNotLimited() {
        String before = balance(ok(call("GET", BASE + "/admin/treasury", bearer(adminToken()), null)), "BESTRIDE");
        assertThat(before).isNull();
        grant(newUser("cust"), "BESTRIDE", "999999");
    }

    @Test
    void grantsSpendTheBudgetAndAreRefusedWhenItRunsOut() {
        JsonNode started = allocate("MATRIMONY", "100", "ADD");
        String start = balance(started, "MATRIMONY");
        assertThat(new java.math.BigDecimal(start)).isGreaterThanOrEqualTo(new java.math.BigDecimal("100"));

        grant(newUser("cust"), "MATRIMONY", "60");
        String afterGrant = balance(ok(call("GET", BASE + "/admin/treasury", bearer(adminToken()), null)), "MATRIMONY");
        assertThat(new java.math.BigDecimal(start).subtract(new java.math.BigDecimal(afterGrant))).isEqualByComparingTo("60");

        // more than what is left
        error(call("POST", BASE + "/admin/grants", bearer(adminToken(), key()),
                Map.of("userId", newUser("cust"), "amount", new java.math.BigDecimal(afterGrant).add(java.math.BigDecimal.ONE).toPlainString(),
                        "appCode", "MATRIMONY", "reason", "too much")), 409, "TREASURY_EXHAUSTED");
        assertThat(balance(ok(call("GET", BASE + "/admin/treasury", bearer(adminToken()), null)), "MATRIMONY")).isEqualTo(afterGrant);
    }

    @Test
    void theBudgetCannotBeReducedBelowZeroAndARepeatedAllocationCountsOnce() {
        String key = key();
        Map<String, String> headers = bearer(adminToken(), key);
        Map<String, Object> body = Map.of("appCode", "FOOD", "amount", "50", "direction", "ADD");
        ok(call("POST", BASE + "/admin/treasury/allocations", headers, body));
        ok(call("POST", BASE + "/admin/treasury/allocations", headers, body));
        assertThat(balance(ok(call("GET", BASE + "/admin/treasury", bearer(adminToken()), null)), "FOOD")).isEqualTo("50.00");

        error(call("POST", BASE + "/admin/treasury/allocations", bearer(adminToken(), key()),
                Map.of("appCode", "FOOD", "amount", "80", "direction", "REMOVE")), 400, "VALIDATION_ERROR");
    }

    @Test
    void anotherOrganizationDoesNotSeeOrSpendTheBudget() {
        assertThat(repository.change("org-a", "MATRIMONY", Money.of("500"), true, "u", null, "ref-" + key(), Instant.now())).isPresent();
        assertThat(repository.balances("org-a")).hasSize(1);
        assertThat(repository.balances("org-b")).isEmpty();
        assertThat(repository.spend("org-b", "MATRIMONY", Money.of("10"), "u", "x-" + key(), Instant.now())).isEqualTo(TreasuryRepository.Spend.NOT_MANAGED);
        assertThat(repository.spend("org-a", "MATRIMONY", Money.of("600"), "u", "y-" + key(), Instant.now())).isEqualTo(TreasuryRepository.Spend.INSUFFICIENT);
    }

    @Test
    void removingFromAnAppWithoutABudgetDoesNotSwitchLimitingOn() {
        error(call("POST", BASE + "/admin/treasury/allocations", bearer(adminToken(), key()),
                Map.of("appCode", "BESTRIDE", "amount", "10", "direction", "REMOVE")), 400, "VALIDATION_ERROR");
        assertThat(balance(ok(call("GET", BASE + "/admin/treasury", bearer(adminToken()), null)), "BESTRIDE")).isNull();
        grant(newUser("cust"), "BESTRIDE", "5");
    }
}
