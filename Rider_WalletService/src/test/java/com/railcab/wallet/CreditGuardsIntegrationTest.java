package com.railcab.wallet;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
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

/**
 * Database-level guards of the internal credit endpoints on the real (embedded) Postgres: one refund credit per refund
 * id whatever the key, one opening balance per user and app under a race, and no silent default organization.
 */
class CreditGuardsIntegrationTest extends AbstractWalletIntegrationTest {

    private static final String REFUND_CREDITS = BASE + "/internal/refund-credits";
    private static final String OPENING_BALANCES = BASE + "/internal/opening-balances";

    private static Map<String, String> refundBody(String customer, String refundId) {
        return Map.of("userId", customer, "appCode", "MATRIMONY", "amount", "30.00", "paymentId", "pay-1",
                "refundId", refundId);
    }

    @Test
    void aDifferentKeyForTheSameRefundIdIsAStable409_andCreditsNothing() {
        String customer = newUser("cust");
        String refundId = "refund-" + newUser("r");
        JsonNode first = ok(call("POST", REFUND_CREDITS, inDefaultTenant(service("REFUND:" + refundId)),
                refundBody(customer, refundId)));

        error(call("POST", REFUND_CREDITS, inDefaultTenant(service(key())), refundBody(customer, refundId)),
                409, "IDEMPOTENCY_CONFLICT");

        assertThat(wallet(customer).get("balance").path("value").asText()).isEqualTo("30.00");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM journal WHERE journal_type = 'REFUND_CREDIT' "
                + "AND reference_id = ?", Integer.class, refundId)).isEqualTo(1);
        // the same key still replays the first journal
        JsonNode again = ok(call("POST", REFUND_CREDITS, inDefaultTenant(service("REFUND:" + refundId)),
                refundBody(customer, refundId)));
        assertThat(again.get("journalId").asText()).isEqualTo(first.get("journalId").asText());
        assertThat(again.get("replayed").asBoolean()).isTrue();
    }

    @Test
    void theRefundCreditIndexIsPerOrganizationAndJournalType() {
        assertThat(jdbc.queryForObject("SELECT indexdef FROM pg_indexes WHERE indexname = 'uk_journal_refund_credit_ref'",
                String.class)).contains("UNIQUE", "tenant_id", "journal_type", "reference_id");
    }

    @Test
    void creditEndpointsRefuseAServiceCallWithoutAnOrganization() {
        String customer = newUser("cust");
        assertThat(call("POST", REFUND_CREDITS, service(key()), refundBody(customer, "r-x")).statusCode()).isEqualTo(400);
        assertThat(call("POST", BASE + "/internal/purchases", service(key()), Map.of("userId", customer,
                "appCode", "MATRIMONY", "amount", "10", "paymentId", "p")).statusCode()).isEqualTo(400);
        assertThat(call("POST", OPENING_BALANCES, service(key()), Map.of("userId", customer, "appCode", "MATRIMONY",
                "amount", "10", "sourceSystem", "S", "sourceRef", "r")).statusCode()).isEqualTo(400);
        // other internal endpoints still default for single-tenant callers
        assertThat(call("GET", BASE + "/internal/users/" + customer + "/balance", service(), null).statusCode())
                .isEqualTo(200);
    }

    @Test
    void concurrentOpeningBalancesForOneUserAndApp_onlyOneWins_theRestAre409_andTheLedgerBalances() throws Exception {
        String customer = newUser("cust");
        int racers = 8;
        List<Callable<HttpResponse<String>>> tasks = new ArrayList<>();
        for (int i = 0; i < racers; i++) {
            String ref = "acct-" + i;
            tasks.add(() -> call("POST", OPENING_BALANCES, inDefaultTenant(service(key())), Map.of("userId", customer,
                    "appCode", "MATRIMONY", "amount", "120.00", "sourceSystem", "PAYMENT_SERVICE", "sourceRef", ref)));
        }
        List<HttpResponse<String>> responses = raceAll(tasks);

        assertThat(responses.stream().filter(r -> r.statusCode() == 200)).as("winners").hasSize(1);
        assertThat(responses.stream().filter(r -> r.statusCode() != 200)).hasSize(racers - 1).allSatisfy(r -> {
            assertThat(r.statusCode()).as(r.body()).isEqualTo(409);
            assertThat(json(r).get("errorCode").asText()).isEqualTo("IDEMPOTENCY_CONFLICT");
        });
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM journal WHERE journal_type = 'OPENING_BALANCE' "
                + "AND subject_user_id = ? AND status = 'POSTED'", Integer.class, customer)).isEqualTo(1);
        JsonNode wallet = wallet(customer);
        assertThat(wallet.get("balance").path("value").asText()).isEqualTo("120.00");
        assertThat(jdbc.queryForObject("SELECT COALESCE(SUM(CASE WHEN direction = 'CREDIT' THEN amount ELSE -amount END), 0) "
                + "FROM ledger_entry WHERE account_id = ?::uuid", BigDecimal.class, wallet.get("accountId").asText()))
                .isEqualByComparingTo("120");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM (SELECT journal_id FROM ledger_entry WHERE journal_id IN "
                + "(SELECT id FROM journal WHERE subject_user_id = ?) GROUP BY journal_id "
                + "HAVING SUM(CASE WHEN direction = 'DEBIT' THEN amount ELSE -amount END) <> 0) t", Integer.class,
                customer)).as("unbalanced journals").isZero();
    }

    @Test
    void concurrentRefundCreditsForOneRefundIdUnderDifferentKeys_onlyOneWins() throws Exception {
        String customer = newUser("cust");
        String refundId = "refund-" + newUser("r");
        List<Callable<HttpResponse<String>>> tasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            tasks.add(() -> call("POST", REFUND_CREDITS, inDefaultTenant(service(key())), refundBody(customer, refundId)));
        }
        List<HttpResponse<String>> responses = raceAll(tasks);

        assertThat(responses.stream().filter(r -> r.statusCode() == 200)).hasSize(1);
        assertThat(responses.stream().filter(r -> r.statusCode() != 200)).hasSize(5)
                .allSatisfy(r -> assertThat(r.statusCode()).as(r.body()).isEqualTo(409));
        assertThat(wallet(customer).get("balance").path("value").asText()).isEqualTo("30.00");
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
}
