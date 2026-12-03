package com.railcab.wallet;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.wallet.application.CommandContext;
import com.railcab.wallet.application.PostingService;
import com.railcab.wallet.application.TransferLeg;
import com.railcab.wallet.config.WalletProperties;
import com.railcab.wallet.domain.model.Money;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Races against the real (embedded) Postgres: the account row locks must keep balances non-negative, admit one journal
 * per idempotency key and never deadlock. Every race starts behind a latch and every wait is bounded.
 */
class WalletPostingConcurrencyIntegrationTest extends AbstractWalletIntegrationTest {

    private static final long WAIT_SECONDS = 120;

    @Autowired
    private PostingService posting;
    @Autowired
    private WalletProperties properties;

    /** Runs the tasks at the same moment on their own threads and returns their results (or fails after a bound). */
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
            assertThat(ready.await(30, TimeUnit.SECONDS)).as("all racers started").isTrue();
            go.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> f : futures) {
                results.add(f.get(WAIT_SECONDS, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
            assertThat(pool.awaitTermination(30, TimeUnit.SECONDS)).as("no thread left running").isTrue();
        }
    }

    private BigDecimal balanceFromEntries(String accountId) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(CASE WHEN direction = 'CREDIT' THEN amount ELSE -amount END), 0) "
                + "FROM ledger_entry WHERE account_id = ?::uuid", BigDecimal.class, accountId);
    }

    private void assertJournalsBalanced(String accountId) {
        Integer unbalanced = jdbc.queryForObject("SELECT COUNT(*) FROM (SELECT journal_id FROM ledger_entry WHERE journal_id IN "
                + "(SELECT DISTINCT journal_id FROM ledger_entry WHERE account_id = ?::uuid) GROUP BY journal_id "
                + "HAVING SUM(CASE WHEN direction = 'DEBIT' THEN amount ELSE -amount END) <> 0) t", Integer.class, accountId);
        assertThat(unbalanced).as("journals of the account whose debits differ from credits").isZero();
    }

    @Test
    void parallelDebitsExceedingTheBalanceSucceedOnlyAsOftenAsTheyAreAffordable() throws Exception {
        String customer = newUser("cust");
        grant(customer, "MATRIMONY", "350");

        List<Callable<HttpResponse<String>>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            tasks.add(() -> consume(customer, "100", key()));
        }
        List<HttpResponse<String>> responses = raceAll(tasks);

        assertThat(responses.stream().filter(r -> r.statusCode() == 200)).as("affordable debits").hasSize(3);
        assertThat(responses.stream().filter(r -> r.statusCode() != 200)).hasSize(5).allSatisfy(r -> {
            assertThat(r.statusCode()).as(r.body()).isEqualTo(409);
            assertThat(json(r).get("errorCode").asText()).isEqualTo("INSUFFICIENT_BALANCE");
        });
        JsonNode wallet = wallet(customer);
        String accountId = wallet.get("accountId").asText();
        assertThat(wallet.get("balance").path("value").asText()).isEqualTo("50.00");
        assertThat(balanceFromEntries(accountId)).isEqualByComparingTo("50");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ledger_entry WHERE account_id = ?::uuid AND balance_after < 0",
                Integer.class, accountId)).isZero();
        assertJournalsBalanced(accountId);
    }

    @Test
    void parallelPostingsWithTheSameKeyAndBodyCreateOneJournalAndReplayTheRest() throws Exception {
        String customer = newUser("cust");
        grant(customer, "MATRIMONY", "500");
        String idempotencyKey = key();

        List<Callable<HttpResponse<String>>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            tasks.add(() -> consume(customer, "40", idempotencyKey));
        }
        List<HttpResponse<String>> responses = raceAll(tasks);

        assertThat(responses).allSatisfy(r -> assertThat(r.statusCode()).as(r.body()).isEqualTo(200));
        List<JsonNode> results = responses.stream().map(r -> json(r).get("responseObject")).toList();
        assertThat(results.stream().map(j -> j.get("journalId").asText()).distinct()).hasSize(1);
        assertThat(results.stream().filter(j -> !j.get("replayed").asBoolean())).hasSize(1);
        assertThat(results.stream().filter(j -> j.get("replayed").asBoolean())).hasSize(7);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM journal WHERE idempotency_key = ?", Integer.class,
                idempotencyKey)).isEqualTo(1);
        assertThat(wallet(customer).get("balance").path("value").asText()).isEqualTo("460.00");
    }

    @Test
    void oppositeTransfersBetweenTwoAccountsNeverDeadlock() throws Exception {
        String a = newUser("cust-a");
        String b = newUser("cust-b");
        grant(a, "MATRIMONY", "1000");
        grant(b, "MATRIMONY", "1000");
        String accountA = wallet(a).get("accountId").asText();
        String accountB = wallet(b).get("accountId").asText();
        String tenant = properties.defaultTenant();
        int rounds = 12;

        for (int round = 0; round < rounds; round++) {
            List<Callable<Boolean>> tasks = List.of(() -> transfer(tenant, a, b), () -> transfer(tenant, b, a));
            assertThat(raceAll(tasks)).as("round %d: both transfers completed", round).containsOnly(true);
        }

        // every transfer moved 10 each way, so both balances are unchanged and nothing was lost
        assertThat(wallet(a).get("balance").path("value").asText()).isEqualTo("1000.00");
        assertThat(wallet(b).get("balance").path("value").asText()).isEqualTo("1000.00");
        assertThat(balanceFromEntries(accountA)).isEqualByComparingTo("1000");
        assertThat(balanceFromEntries(accountB)).isEqualByComparingTo("1000");
        assertJournalsBalanced(accountA);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM journal WHERE journal_type = 'MEMBER_TRANSFER' AND "
                + "initiated_by_user_id IN (?, ?)", Integer.class, a, b)).isEqualTo(rounds * 2);
    }

    /**
     * Opposite ride settlements, with and without a fee, raced against consumes of both wallets: every posting needs
     * the two wallets and most need the app's shared revenue account. Party accounts are locked before system accounts,
     * each by id, so all of them must finish in every round, and the money must add up.
     */
    @Test
    void crossingSettlementsAndConsumesOnASharedRevenueAccountNeverDeadlock() throws Exception {
        String a = newUser("rider-a");
        String b = newUser("rider-b");
        grant(a, "BESTRIDE", "1000");
        grant(b, "BESTRIDE", "1000");
        String tenant = properties.defaultTenant();
        int rounds = 8;

        for (int round = 0; round < rounds; round++) {
            List<Callable<Boolean>> tasks = List.of(
                    () -> settle(tenant, a, b, "10", "1"),
                    () -> settle(tenant, b, a, "10", "1"),
                    () -> settle(tenant, a, b, "5", "0"),
                    () -> settle(tenant, b, a, "5", "0"),
                    () -> consumeAsService(tenant, a, "2"),
                    () -> consumeAsService(tenant, b, "2"));
            assertThat(raceAll(tasks)).as("round %d: every posting completed", round).containsOnly(true);
        }

        // each round: a and b each pay 10+5 and receive 9+5, and each consume 2, so each ends 3 lower per round
        String expected = new BigDecimal("1000").subtract(new BigDecimal(3 * rounds)).setScale(2).toPlainString();
        assertThat(wallet(a).get("balance").path("value").asText()).isEqualTo(expected);
        assertThat(wallet(b).get("balance").path("value").asText()).isEqualTo(expected);
        String accountA = wallet(a).get("accountId").asText();
        assertThat(balanceFromEntries(accountA)).isEqualByComparingTo(expected);
        assertJournalsBalanced(accountA);
        assertThat(jdbc.queryForObject("SELECT COALESCE(SUM(remaining_amount), 0) FROM credit_lot WHERE customer_account_id = ?::uuid",
                BigDecimal.class, accountA)).as("lots still equal the wallet balance").isEqualByComparingTo(expected);
    }

    private boolean settle(String tenant, String payer, String payee, String amount, String fee) {
        CommandContext ctx = new CommandContext(tenant, payer, "CUSTOMER", payer, key(), UUID.randomUUID().toString(), null);
        posting.settleRide(ctx, payer, payee, "BESTRIDE", Money.of(amount), Money.of(fee), "RIDE", key(), "race");
        return true;
    }

    private boolean consumeAsService(String tenant, String user, String amount) {
        CommandContext ctx = new CommandContext(tenant, user, "CUSTOMER", user, key(), UUID.randomUUID().toString(), null);
        posting.consume(ctx, user, "BESTRIDE", Money.of(amount), "RIDE", key(), "race");
        return true;
    }

    private boolean transfer(String tenant, String from, String to) {
        String idempotencyKey = key();
        CommandContext ctx = new CommandContext(tenant, from, "CUSTOMER", from, idempotencyKey,
                UUID.randomUUID().toString(), null);
        posting.transfer(ctx, from, "MATRIMONY", List.of(new TransferLeg(to, Money.of("10"))), "race");
        return true;
    }
}
