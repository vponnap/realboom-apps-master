package com.railcab.searchsync.application.sync;

import static org.assertj.core.api.Assertions.assertThat;

import com.railcab.searchsync.domain.error.InvalidJobException;
import com.railcab.searchsync.domain.error.ParityMismatchException;
import com.railcab.searchsync.domain.error.RejectedRecordsException;
import com.railcab.searchsync.domain.error.SafetyAbortException;
import com.railcab.searchsync.domain.index.BulkAction;
import com.railcab.searchsync.domain.rules.RetryPolicy;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** Pure policies: retry delays, watermark rules, bulk sizing, exit codes. */
class PoliciesTest {

    @Test
    void retryDelaysDoubleAreCappedAndJittered() {
        RetryPolicy full = new RetryPolicy(5, Duration.ofMillis(100), Duration.ofMillis(500), () -> 1.0);
        assertThat(full.delay(0)).isEqualTo(Duration.ofMillis(100));
        assertThat(full.delay(1)).isEqualTo(Duration.ofMillis(200));
        assertThat(full.delay(2)).isEqualTo(Duration.ofMillis(400));
        assertThat(full.delay(3)).isEqualTo(Duration.ofMillis(500));
        assertThat(full.delay(30)).isEqualTo(Duration.ofMillis(500));
        RetryPolicy low = new RetryPolicy(5, Duration.ofMillis(100), Duration.ofMillis(500), () -> 0.0);
        assertThat(low.delay(1)).isEqualTo(Duration.ofMillis(100));
        assertThat(full.canRetry(4)).isTrue();
        assertThat(full.canRetry(5)).isFalse();
    }

    @Test
    void onlyThrottlingAndAvailabilityStatusesAreTransient() {
        for (int status : new int[] {429, 502, 503, 504}) {
            assertThat(RetryPolicy.isTransientStatus(status)).as("" + status).isTrue();
        }
        for (int status : new int[] {400, 401, 403, 404, 409, 500}) {
            assertThat(RetryPolicy.isTransientStatus(status)).as("" + status).isFalse();
        }
        assertThat(RetryPolicy.isRetryableItemStatus(429)).isTrue();
        assertThat(RetryPolicy.isRetryableItemStatus(503)).isTrue();
        assertThat(RetryPolicy.isRetryableItemStatus(400)).isFalse();
    }

    @Test
    void theWatermarkNeverMovesPastTheRunStartOrBackwardsToNothing() {
        Instant start = Instant.parse("2026-07-01T10:00:00Z");
        assertThat(WatermarkPolicy.candidate(null, start)).isNull();
        assertThat(WatermarkPolicy.candidate(Instant.parse("2026-07-01T09:00:00Z"), start)).isEqualTo(Instant.parse("2026-07-01T09:00:00Z"));
        assertThat(WatermarkPolicy.candidate(Instant.parse("2026-07-02T09:00:00Z"), start)).isEqualTo(start);
        assertThat(WatermarkPolicy.readFrom(start, Duration.ofMinutes(10))).isEqualTo(Instant.parse("2026-07-01T09:50:00Z"));
        assertThat(WatermarkPolicy.lag(start.plusSeconds(90), start)).isEqualTo(Duration.ofSeconds(90));
        assertThat(WatermarkPolicy.lag(start.minusSeconds(5), start)).isEqualTo(Duration.ZERO);
    }

    @Test
    void bulkSizingCountsActionLineSourceAndNewlines() {
        String source = "{\"a\":1}";
        // {"index":{"_index":"i","_id":"d"}}\n  =  35 chars + newline;  source + newline
        int expected = "{\"index\":{\"_index\":\"i\",\"_id\":\"d\"}}".length() + 1 + source.length() + 1;
        assertThat(BulkSizing.bytesOf(BulkAction.Type.INDEX, "i", "d", source)).isEqualTo(expected);
        assertThat(BulkSizing.bytesOf(BulkAction.Type.DELETE, "i", "d", null))
                .isEqualTo("{\"delete\":{\"_index\":\"i\",\"_id\":\"d\"}}".length() + 1);
        assertThat(BulkSizing.bytesOf(BulkAction.Type.MERGE, "i", "d", source))
                .isEqualTo("{\"update\":{\"_index\":\"i\",\"_id\":\"d\"}}".length() + 1 + BulkSizing.mergeBody(source).length() + 1);
        // multi-byte characters count as bytes
        assertThat(BulkSizing.bytesOf(BulkAction.Type.INDEX, "i", "d", "{\"a\":\"€\"}")).isEqualTo(
                "{\"index\":{\"_index\":\"i\",\"_id\":\"d\"}}".length() + 1 + 9 + 2 + 1);
    }

    @Test
    void exitCodesFollowTheDocumentedMapping() {
        assertThat(ExitCodes.of(null)).isEqualTo(0);
        assertThat(ExitCodes.of(new IllegalStateException("x"))).isEqualTo(1);
        assertThat(ExitCodes.of(new InvalidJobException("x"))).isEqualTo(2);
        assertThat(ExitCodes.of(new RejectedRecordsException("x"))).isEqualTo(3);
        assertThat(ExitCodes.of(new SafetyAbortException("x"))).isEqualTo(4);
        assertThat(ExitCodes.of(new ParityMismatchException("x"))).isEqualTo(5);
        assertThat(ExitCodes.of(new RuntimeException("wrapper", new SafetyAbortException("inner")))).isEqualTo(4);
        assertThat(ExitCodes.label(0)).isEqualTo("success");
        assertThat(ExitCodes.label(3)).isEqualTo("rejected");
        assertThat(ExitCodes.label(1)).isEqualTo("failed");
    }
}
