package com.railcab.searchsync.application.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.railcab.searchsync.domain.error.FatalIndexException;
import com.railcab.searchsync.domain.error.TransientIndexException;
import com.railcab.searchsync.domain.index.BulkAction;
import com.railcab.searchsync.domain.job.JobSpec;
import com.railcab.searchsync.domain.job.SyncMode;
import com.railcab.searchsync.domain.rules.RetryPolicy;
import com.railcab.searchsync.support.FakeSearchIndex;
import com.railcab.searchsync.support.InMemoryStores;
import com.railcab.searchsync.support.TestJobs;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Byte-bounded requests, retry of only 429/503, rejection of oversize documents, failure on mapping/auth errors. */
class BoundedBulkSenderTest {

    private final FakeSearchIndex index = new FakeSearchIndex();
    private final InMemoryStores.Rejected rejected = new InMemoryStores.Rejected();
    private final List<Duration> sleeps = new ArrayList<>();

    private BoundedBulkSender sender(int maxBytes, int retries, int skipLimit) {
        JobSpec job = TestJobs.users(TestJobs.tuning(100, maxBytes, retries, skipLimit));
        RunContext run = TestJobs.run(job, TestJobs.options(SyncMode.FULL), rejected);
        RetryPolicy policy = new RetryPolicy(retries, Duration.ofMillis(100), Duration.ofSeconds(1), () -> 1.0);
        return new BoundedBulkSender(index, policy, sleeps::add, run, TestJobs.INDEX);
    }

    private static BulkAction action(String id, int padding) {
        String source = "{\"model\":\"USER\",\"modelKey\":\"" + id + "\",\"text1\":\"" + "x".repeat(padding) + "\"}";
        return new BulkAction(BulkAction.Type.INDEX, "user:" + id, source, BulkSizing.bytesOf(BulkAction.Type.INDEX, TestJobs.INDEX, "user:" + id, source));
    }

    @Test
    void requestsAreCutByBytesNotByItemCount() {
        List<BulkAction> actions = List.of(action("a", 600), action("b", 600), action("c", 600), action("d", 600));
        int one = actions.get(0).bytes();
        BoundedBulkSender sender = sender(one * 2 + 10, 0, 10);
        assertThat(sender.send(actions)).isEqualTo(4);
        assertThat(index.requests).hasSize(2);
        assertThat(index.requests).allSatisfy(r -> assertThat(r.stream().mapToInt(BulkAction::bytes).sum()).isLessThanOrEqualTo(one * 2 + 10));
        assertThat(index.documents).hasSize(4);
    }

    @Test
    void aSingleOversizeDocumentIsRejectedAndNeverSent() {
        BulkAction big = action("big", 5000);
        BoundedBulkSender sender = sender(2048, 0, 10);
        assertThat(sender.send(List.of(action("a", 10), big))).isEqualTo(1);
        assertThat(index.documents).containsOnlyKeys("user:a");
        assertThat(rejected.records).singleElement().satisfies(r -> {
            assertThat(r.key()).isEqualTo("user:big");
            assertThat(r.stage()).isEqualTo("WRITE");
            assertThat(r.reason()).isEqualTo("DOCUMENT_EXCEEDS_BULK_BYTE_LIMIT");
            assertThat(r.runId()).isEqualTo("run00001");
        });
    }

    @Test
    void requestLevel429And503AreRetriedWithGrowingBackoff() {
        index.requestFailures.addAll(List.of(429, 503));
        assertThat(sender(1 << 20, 3, 10).send(List.of(action("a", 10)))).isEqualTo(1);
        assertThat(index.requests).hasSize(3);
        assertThat(sleeps).containsExactly(Duration.ofMillis(100), Duration.ofMillis(200));
        assertThat(index.documents).containsKey("user:a");
    }

    @Test
    void retriesAreLimitedAndTheFailureSurfaces() {
        index.requestFailures.addAll(List.of(503, 503, 503, 503));
        assertThatThrownBy(() -> sender(1 << 20, 2, 10).send(List.of(action("a", 10)))).isInstanceOf(TransientIndexException.class);
        assertThat(index.requests).hasSize(3);
    }

    @Test
    void mappingAndAuthErrorsAreNotRetriedAndFailTheRun() {
        index.requestFailures.add(400);
        assertThatThrownBy(() -> sender(1 << 20, 3, 10).send(List.of(action("a", 10)))).isInstanceOf(FatalIndexException.class);
        assertThat(index.requests).hasSize(1);
        assertThat(sleeps).isEmpty();
        index.requestFailures.add(403);
        assertThatThrownBy(() -> sender(1 << 20, 3, 10).send(List.of(action("a", 10)))).isInstanceOf(FatalIndexException.class);
    }

    @Test
    void onlyTheItemsRefusedWith429Or503AreResent() {
        index.itemFailures.put("user:b", new ArrayDeque<>(List.of(429)));
        assertThat(sender(1 << 20, 3, 10).send(List.of(action("a", 10), action("b", 10), action("c", 10)))).isEqualTo(3);
        assertThat(index.requests).hasSize(2);
        assertThat(index.requests.get(1)).extracting(BulkAction::id).containsExactly("user:b");
        assertThat(rejected.records).isEmpty();
    }

    @Test
    void anItemRefusedForAnotherReasonIsRejectedAndTheRestContinues() {
        index.itemFailures.put("user:b", new ArrayDeque<>(List.of(400)));
        assertThat(sender(1 << 20, 3, 10).send(List.of(action("a", 10), action("b", 10), action("c", 10)))).isEqualTo(2);
        assertThat(rejected.records).singleElement().satisfies(r -> {
            assertThat(r.key()).isEqualTo("user:b");
            assertThat(r.stage()).isEqualTo("BULK");
            assertThat(r.reason()).startsWith("HTTP_400");
        });
        assertThat(index.documents).containsOnlyKeys("user:a", "user:c");
    }

    @Test
    void tooManyRejectionsFailTheRun() {
        index.itemFailures.put("user:a", new ArrayDeque<>(List.of(400)));
        index.itemFailures.put("user:b", new ArrayDeque<>(List.of(400)));
        assertThatThrownBy(() -> sender(1 << 20, 3, 1).send(List.of(action("a", 10), action("b", 10))))
                .isInstanceOf(FatalIndexException.class).hasMessageContaining("rejected");
    }

    @Test
    void anItemAuthFailureFailsTheRunAtOnce() {
        index.itemFailures.put("user:a", new ArrayDeque<>(List.of(403)));
        assertThatThrownBy(() -> sender(1 << 20, 3, 10).send(List.of(action("a", 10)))).isInstanceOf(FatalIndexException.class);
    }

    @Test
    void persistentItemThrottlingExhaustsTheRetries() {
        index.itemFailures.put("user:a", new ArrayDeque<>(List.of(429, 429, 429, 429)));
        assertThatThrownBy(() -> sender(1 << 20, 2, 10).send(List.of(action("a", 10)))).isInstanceOf(TransientIndexException.class);
    }
}
