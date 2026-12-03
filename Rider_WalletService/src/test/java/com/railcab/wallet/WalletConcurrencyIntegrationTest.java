package com.railcab.wallet;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;

import static org.assertj.core.api.Assertions.assertThat;

/** Races on one wallet: row locks prevent overdrafts and the idempotency key admits exactly one journal. */
class WalletConcurrencyIntegrationTest extends AbstractWalletIntegrationTest {

    private List<HttpResponse<String>> race(int threads, IntFunction<HttpResponse<String>> request) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            CountDownLatch ready = new CountDownLatch(threads);
            CountDownLatch go = new CountDownLatch(1);
            List<Future<HttpResponse<String>>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                int n = i;
                Callable<HttpResponse<String>> task = () -> {
                    ready.countDown();
                    go.await();
                    return request.apply(n);
                };
                futures.add(pool.submit(task));
            }
            assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            List<HttpResponse<String>> responses = new ArrayList<>();
            for (Future<HttpResponse<String>> f : futures) {
                responses.add(f.get(120, TimeUnit.SECONDS));
            }
            return responses;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentConsumesNeverOverdrawAndTheBalanceEqualsTheEntries() throws Exception {
        String customer = newUser("cust");
        grant(customer, "MATRIMONY", "600");
        grant(customer, "FOOD", "400");

        List<HttpResponse<String>> responses = race(20, n -> consume(customer, "100", key()));

        long succeeded = responses.stream().filter(r -> r.statusCode() == 200).count();
        List<HttpResponse<String>> refused = responses.stream().filter(r -> r.statusCode() != 200).toList();
        assertThat(succeeded).isEqualTo(10);
        assertThat(refused).hasSize(10).allSatisfy(r -> {
            assertThat(r.statusCode()).as(r.body()).isEqualTo(409);
            assertThat(json(r).get("errorCode").asText()).isEqualTo("INSUFFICIENT_BALANCE");
        });

        JsonNode wallet = wallet(customer);
        assertThat(wallet.get("balance").path("value").asText()).isEqualTo("0.00");
        String accountId = wallet.get("accountId").asText();
        BigDecimal fromEntries = jdbc.queryForObject("SELECT COALESCE(SUM(CASE WHEN direction = 'CREDIT' THEN amount "
                + "ELSE -amount END), 0) FROM ledger_entry WHERE account_id = ?::uuid", BigDecimal.class, accountId);
        BigDecimal cached = jdbc.queryForObject("SELECT balance FROM ledger_account WHERE id = ?::uuid",
                BigDecimal.class, accountId);
        assertThat(fromEntries).isEqualByComparingTo(cached).isEqualByComparingTo("0");
        BigDecimal lots = jdbc.queryForObject("SELECT COALESCE(SUM(remaining_amount), 0) FROM credit_lot "
                + "WHERE customer_account_id = ?::uuid", BigDecimal.class, accountId);
        assertThat(lots).isEqualByComparingTo("0");
        Integer negative = jdbc.queryForObject("SELECT COUNT(*) FROM ledger_entry WHERE account_id = ?::uuid "
                + "AND balance_after < 0", Integer.class, accountId);
        assertThat(negative).isZero();
    }

    @Test
    void sameIdempotencyKeyConcurrentlyPostsExactlyOneJournal() throws Exception {
        String customer = newUser("cust");
        grant(customer, "MATRIMONY", "1000");
        String key = key();

        List<HttpResponse<String>> responses = race(10, n -> consume(customer, "75", key));

        assertThat(responses).allSatisfy(r -> assertThat(r.statusCode()).as(r.body()).isEqualTo(200));
        List<JsonNode> journals = responses.stream().map(r -> json(r).get("responseObject")).toList();
        assertThat(journals.stream().map(j -> j.get("journalId").asText()).distinct()).hasSize(1);
        assertThat(journals.stream().filter(j -> !j.get("replayed").asBoolean())).hasSize(1);
        assertThat(journals.stream().filter(j -> j.get("replayed").asBoolean())).hasSize(9);

        Integer stored = jdbc.queryForObject("SELECT COUNT(*) FROM journal WHERE idempotency_key = ?", Integer.class,
                key);
        assertThat(stored).isEqualTo(1);
        assertThat(wallet(customer).get("balance").path("value").asText()).isEqualTo("925.00");
    }

    @Test
    void concurrentAgentLoadsNeverExceedTheFloat() throws Exception {
        String agent = newUser("agent");
        topUp(agent, "500");

        List<HttpResponse<String>> responses = race(8, n -> load(agent, newUser("cust"), "100"));

        assertThat(responses.stream().filter(r -> r.statusCode() == 200)).hasSize(5);
        assertThat(responses.stream().filter(r -> r.statusCode() == 409)).hasSize(3);
        JsonNode agentMe = ok(call("GET", BASE + "/agent/me", bearer(agentToken(agent)), null));
        assertThat(agentMe.get("floatBalance").path("value").asText()).isEqualTo("0.00");
    }
}
