package com.railcab.wallet;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.wallet.domain.FloatNotificationCodes;
import com.railcab.wallet.domain.port.FloatNotifier;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;

import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Partner float over HTTP against the embedded Postgres: the credit limit is enforced under the account lock (so parallel
 * debits can never overdraw beyond it), the internal paths demand an organization, the self and admin reads, and the
 * once-per-crossing notification.
 */
class PartnerFloatIntegrationTest extends AbstractWalletIntegrationTest {

    private static final String PF = BASE + "/internal/partner-floats";

    private Map<String, String> internal(String idempotencyKey) {
        return inDefaultTenant(service(idempotencyKey));
    }

    private Map<String, Object> move(String user, String amount, String ref) {
        return Map.of("userId", user, "appCode", "MATRIMONY", "amount", amount, "referenceType", "FRANCHISE_SALE",
                "referenceId", ref, "description", "sale " + ref);
    }

    private JsonNode fundAndLimit(String user, String funds, String limit) {
        if (!"0".equals(funds)) {
            ok(call("POST", PF + "/top-ups", internal(key()), move(user, funds, "pay-" + user)));
        }
        ok(call("PUT", BASE + "/admin/agents/" + user + "/credit-limit", bearer(adminToken()),
                Map.of("creditLimit", limit, "reason", "agreed with the partner")));
        return ok(call("GET", BASE + "/admin/partner-floats/" + user, bearer(adminToken()), null));
    }

    private <T> List<T> raceAll(List<Callable<T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        try {
            CountDownLatch ready = new CountDownLatch(tasks.size());
            CountDownLatch go = new CountDownLatch(1);
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return task.call();
                }));
            }
            assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> f : futures) {
                results.add(f.get(120, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void creditLimitStopsADebitAtTheBoundaryWith409AndTheSummaryShowsAvailableAndCreditUsed() {
        String partner = newUser("partner");
        JsonNode summary = fundAndLimit(partner, "100", "50");
        assertThat(summary.get("balance").path("value").asText()).isEqualTo("100.00");
        assertThat(summary.get("creditLimit").path("value").asText()).isEqualTo("50.00");
        assertThat(summary.get("available").path("value").asText()).isEqualTo("150.00");
        assertThat(summary.get("creditLimitSetBy").asText()).isEqualTo("admin-1");
        assertThat(summary.get("creditLimitReason").asText()).isEqualTo("agreed with the partner");

        ok(call("POST", PF + "/debits", internal(key()), move(partner, "150", "sale-1")));
        error(call("POST", PF + "/debits", internal(key()), move(partner, "0.01", "sale-2")), 409, "FLOAT_LIMIT_EXCEEDED");

        JsonNode mine = ok(call("GET", BASE + "/float/me", bearer(token(partner, null, "PARTNER")), null));
        assertThat(mine.get("balance").path("value").asText()).isEqualTo("-50.00");
        assertThat(mine.get("available").path("value").asText()).isEqualTo("0.00");
        assertThat(mine.get("creditUsed").path("value").asText()).isEqualTo("50.00");
        assertThat(mine.get("status").asText()).isEqualTo("ACTIVE");
    }

    @Test
    void parallelDebitsCanNeverOverdrawBeyondTheCreditLimit() throws Exception {
        String partner = newUser("partner");
        fundAndLimit(partner, "0", "100");

        List<Callable<HttpResponse<String>>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            String ref = "sale-" + i;
            tasks.add(() -> call("POST", PF + "/debits", internal(key()), move(partner, "30", ref)));
        }
        List<HttpResponse<String>> responses = raceAll(tasks);

        assertThat(responses.stream().filter(r -> r.statusCode() == 200)).as("debits that fit in the limit").hasSize(3);
        assertThat(responses.stream().filter(r -> r.statusCode() != 200)).hasSize(5).allSatisfy(r -> {
            assertThat(r.statusCode()).as(r.body()).isEqualTo(409);
            assertThat(json(r).get("errorCode").asText()).isEqualTo("FLOAT_LIMIT_EXCEEDED");
        });
        JsonNode mine = ok(call("GET", BASE + "/float/me", bearer(token(partner, null, "PARTNER")), null));
        String accountId = mine.get("accountId").asText();
        assertThat(mine.get("balance").path("value").asText()).isEqualTo("-90.00");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ledger_entry WHERE account_id = ?::uuid AND balance_after < -100",
                Integer.class, accountId)).isZero();
    }

    @Test
    void parallelRetriesWithTheSameKeyPostOnce() throws Exception {
        String partner = newUser("partner");
        fundAndLimit(partner, "500", "0");
        String idempotencyKey = key();

        List<Callable<HttpResponse<String>>> tasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            tasks.add(() -> call("POST", PF + "/debits", internal(idempotencyKey), move(partner, "40", "sale-same")));
        }
        List<HttpResponse<String>> responses = raceAll(tasks);

        assertThat(responses).allSatisfy(r -> assertThat(r.statusCode()).as(r.body()).isEqualTo(200));
        assertThat(responses.stream().map(r -> json(r).get("responseObject").get("journalId").asText()).distinct()).hasSize(1);
        assertThat(ok(call("GET", PF + "/" + partner, internal(key()), null)).get("balance").path("value").asText()).isEqualTo("460.00");
    }

    @Test
    void internalPartnerFloatPathsRequireAnOrganizationAndAServiceToken() {
        String partner = newUser("partner");
        // no X-Tenant-Id: never falls back to the default organization
        assertThat(call("POST", PF + "/debits", service(key()), move(partner, "1", "s")).statusCode()).isEqualTo(400);
        assertThat(call("GET", PF + "/" + partner, service(), null).statusCode()).isEqualTo(400);
        // a user token is not a service call
        assertThat(call("POST", PF + "/debits", bearer(adminToken(), key()), move(partner, "1", "s")).statusCode())
                .isIn(401, 403);
        // missing idempotency key
        error(call("POST", PF + "/debits", inDefaultTenant(service()), move(partner, "1", "s")), 400, "IDEMPOTENCY_KEY_REQUIRED");
    }

    @Test
    void anotherOrganizationDoesNotSeeOrSpendTheFloat() {
        String partner = newUser("partner");
        fundAndLimit(partner, "100", "1000");

        Map<String, String> otherOrg = inTenant(service(key()), "org-b");
        error(call("POST", PF + "/debits", otherOrg, move(partner, "1", "sale-x")), 409, "FLOAT_LIMIT_EXCEEDED");
        JsonNode seenByOther = ok(call("GET", PF + "/" + partner, inTenant(service(), "org-b"), null));
        assertThat(seenByOther.get("accountId").isNull()).isTrue();
        assertThat(seenByOther.get("available").path("value").asText()).isEqualTo("0.00");
        assertThat(ok(call("GET", PF + "/" + partner, internal(key()), null)).get("balance").path("value").asText()).isEqualTo("100.00");
    }

    @Test
    void aFrozenFloatRefusesDebitsAndCredits() {
        String partner = newUser("partner");
        JsonNode summary = fundAndLimit(partner, "100", "0");
        ok(call("PUT", BASE + "/admin/accounts/" + summary.get("accountId").asText() + "/status", bearer(adminToken()),
                Map.of("status", "FROZEN", "reason", "investigation")));

        error(call("POST", PF + "/debits", internal(key()), move(partner, "1", "s")), 409, "ACCOUNT_FROZEN");
        error(call("POST", PF + "/credits", internal(key()), move(partner, "1", "s")), 409, "ACCOUNT_FROZEN");
    }

    @Test
    void thresholdCrossingSendsOneNoticeAndTheFloatShowsInTheBelowAlertList() {
        String partner = newUser("partner");
        fundAndLimit(partner, "100", "0");
        JsonNode set = ok(call("PUT", BASE + "/admin/partner-floats/" + partner + "/alert-threshold", bearer(adminToken()),
                Map.of("threshold", "60", "reason", "keep 60 for the week")));
        assertThat(set.get("alertThreshold").path("value").asText()).isEqualTo("60.00");
        assertThat(set.get("belowAlert").asBoolean()).isFalse();

        ok(call("POST", PF + "/debits", internal(key()), move(partner, "20", "s-1")));
        ok(call("POST", PF + "/debits", internal(key()), move(partner, "30", "s-2")));
        ok(call("POST", PF + "/debits", internal(key()), move(partner, "10", "s-3")));

        verify(floatNotifier, timeout(2000).times(1)).notifyHolder(ArgumentMatchers.argThat(
                (FloatNotifier.FloatNotice n) -> partner.equals(n.userId())
                        && FloatNotificationCodes.LOW_BALANCE.equals(n.eventCode())));
        verify(floatNotifier, times(1)).notifyHolder(ArgumentMatchers.argThat(
                (FloatNotifier.FloatNotice n) -> partner.equals(n.userId())));

        JsonNode page = ok(call("GET", BASE + "/admin/partner-float-alerts?size=100", bearer(adminToken()), null));
        List<String> users = new ArrayList<>();
        page.get("content").forEach(n -> users.add(n.get("userId").asText()));
        assertThat(users).contains(partner);
        JsonNode row = null;
        for (JsonNode n : page.get("content")) {
            if (partner.equals(n.get("userId").asText())) {
                row = n;
            }
        }
        assertThat(row).isNotNull();
        assertThat(row.get("balance").path("value").asText()).isEqualTo("40.00");
        assertThat(row.get("belowAlert").asBoolean()).isTrue();
    }

    @Test
    void adminSettlementMovesTheFloatWithAReasonAndIsReplayedOnTheSameKey() {
        String partner = newUser("partner");
        fundAndLimit(partner, "100", "0");
        String idempotencyKey = key();
        Map<String, Object> body = Map.of("appCode", "MATRIMONY", "amount", "30", "direction", "DEBIT", "reason", "month end");

        JsonNode first = ok(call("POST", BASE + "/admin/partner-floats/" + partner + "/settlements",
                bearer(adminToken(), idempotencyKey), body));
        JsonNode again = ok(call("POST", BASE + "/admin/partner-floats/" + partner + "/settlements",
                bearer(adminToken(), idempotencyKey), body));
        assertThat(first.get("journalType").asText()).isEqualTo("PARTNER_FLOAT_SETTLEMENT");
        assertThat(again.get("replayed").asBoolean()).isTrue();
        assertThat(ok(call("GET", BASE + "/admin/partner-floats/" + partner, bearer(adminToken()), null))
                .get("balance").path("value").asText()).isEqualTo("70.00");
        error(call("POST", BASE + "/admin/partner-floats/" + partner + "/settlements", bearer(adminToken(), key()),
                Map.of("appCode", "MATRIMONY", "amount", "71", "direction", "DEBIT", "reason", "too much")),
                409, "FLOAT_LIMIT_EXCEEDED");
    }

    @Test
    void partnerFloatMovementsAppearOnTheStatementWithTheirOwnCategories() {
        String partner = newUser("partner");
        fundAndLimit(partner, "100", "0");
        ok(call("POST", PF + "/debits", internal(key()), move(partner, "25", "sale-1")));

        JsonNode statement = ok(call("GET", BASE + "/admin/users/" + partner + "/statement?account=FLOAT",
                bearer(adminToken()), null));
        assertThat(statement.toString()).contains("PARTNER_FLOAT_DEBIT");
    }
}
