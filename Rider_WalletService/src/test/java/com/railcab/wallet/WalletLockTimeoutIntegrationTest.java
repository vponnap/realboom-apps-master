package com.railcab.wallet;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.http.HttpResponse;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Bounded lock wait on the real Postgres: while another transaction holds the account row lock, a posting fails with
 * 409 BUSY after about the configured timeout (1s here) and posts nothing; a retry with the same key works once the
 * lock is gone.
 */
@TestPropertySource(properties = "railcab.wallet.posting.lock-timeout=1s")
class WalletLockTimeoutIntegrationTest extends AbstractWalletIntegrationTest {

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void aPostingBehindAHeldAccountLockFailsWithBusyAfterTheTimeoutAndPostsNothing() throws Exception {
        String customer = newUser("cust");
        grant(customer, "MATRIMONY", "500");
        String accountId = wallet(customer).get("accountId").asText();
        String idempotencyKey = key();

        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService holder = Executors.newSingleThreadExecutor();
        try {
            CompletableFuture<Void> holding = CompletableFuture.runAsync(() ->
                    new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                        jdbc.queryForObject("SELECT id FROM ledger_account WHERE id = ?::uuid FOR UPDATE", String.class,
                                accountId);
                        locked.countDown();
                        try {
                            if (!release.await(60, TimeUnit.SECONDS)) {
                                throw new IllegalStateException("lock holder was never released");
                            }
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    }), holder);
            assertThat(locked.await(30, TimeUnit.SECONDS)).as("row lock taken").isTrue();

            long started = System.nanoTime();
            HttpResponse<String> response = consume(customer, "100", idempotencyKey);
            long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);

            JsonNode body = error(response, 409, "BUSY");
            assertThat(body.get("message").asText())
                    .isEqualTo("Another request for this account is being processed, please retry shortly");
            assertThat(elapsedMs).as("waited about the 1s timeout, not forever").isBetween(800L, 20_000L);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM journal WHERE idempotency_key = ?", Integer.class,
                    idempotencyKey)).as("nothing posted").isZero();

            release.countDown();
            holding.get(30, TimeUnit.SECONDS);

            assertThat(wallet(customer).get("balance").path("value").asText()).isEqualTo("500.00");
            // the caller retries with the same key: it is a first-time post, not a replay
            JsonNode retried = ok(consume(customer, "100", idempotencyKey));
            assertThat(retried.get("replayed").asBoolean()).isFalse();
            assertThat(wallet(customer).get("balance").path("value").asText()).isEqualTo("400.00");
        } finally {
            release.countDown();
            holder.shutdownNow();
            assertThat(holder.awaitTermination(30, TimeUnit.SECONDS)).as("lock holder thread ended").isTrue();
        }
    }
}
