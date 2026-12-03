package com.railcab.searchsync.application.sync;

import com.railcab.searchsync.domain.error.FatalIndexException;
import com.railcab.searchsync.domain.error.TransientIndexException;
import com.railcab.searchsync.domain.index.BulkAction;
import com.railcab.searchsync.domain.index.BulkOutcome;
import com.railcab.searchsync.domain.index.SearchIndexGateway;
import com.railcab.searchsync.domain.rules.RetryPolicy;
import com.railcab.searchsync.domain.store.RejectionConstants;
import com.railcab.searchsync.domain.store.RejectionStage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sends actions to the index in bulk requests bounded by BYTES (not by item count), retrying only what is transient:
 * request-level 429/502/503/504 and I/O failures resend the whole request, item-level 429/503 resend only those items,
 * each after an exponential backoff with jitter. An action larger than the limit is rejected, never sent. Any other
 * item failure is rejected and recorded; a request-level 4xx (authentication, mapping, bad request) fails the run.
 */
public final class BoundedBulkSender {

    private static final Logger LOG = LoggerFactory.getLogger(BoundedBulkSender.class);

    private final SearchIndexGateway gateway;
    private final RetryPolicy retry;
    private final Sleeper sleeper;
    private final RunContext run;
    private final String index;
    private final int maxBytes;
    private final int skipLimit;

    public BoundedBulkSender(SearchIndexGateway gateway, RetryPolicy retry, Sleeper sleeper, RunContext run, String index) {
        this.gateway = gateway;
        this.retry = retry;
        this.sleeper = sleeper;
        this.run = run;
        this.index = index;
        this.maxBytes = run.job().tuning().maxBulkBytes();
        this.skipLimit = run.job().tuning().skipLimit();
    }

    /**
     * Sends the actions.
     *
     * @return how many were acknowledged by the index
     */
    public long send(List<BulkAction> actions) {
        long acknowledged = 0;
        List<BulkAction> batch = new ArrayList<>();
        long batchBytes = 0;
        for (BulkAction action : actions) {
            if (action.bytes() > maxBytes) {
                run.rejectOnWrite(action.id(), RejectionStage.WRITE, RejectionConstants.DOCUMENT_EXCEEDS_BULK_BYTE_LIMIT, skipLimit);
                continue;
            }
            if (!batch.isEmpty() && batchBytes + action.bytes() > maxBytes) {
                acknowledged += sendWithRetry(batch);
                batch = new ArrayList<>();
                batchBytes = 0;
            }
            batch.add(action);
            batchBytes += action.bytes();
        }
        if (!batch.isEmpty()) {
            acknowledged += sendWithRetry(batch);
        }
        return acknowledged;
    }

    private long sendWithRetry(List<BulkAction> batch) {
        List<BulkAction> pending = batch;
        long acknowledged = 0;
        int retriesDone = 0;
        while (true) {
            long start = System.nanoTime();
            BulkOutcome outcome;
            try {
                outcome = gateway.bulk(index, pending);
            } catch (TransientIndexException e) {
                if (!retry.canRetry(retriesDone)) {
                    throw e;
                }
                pause(retriesDone, pending.size(), e.getMessage());
                retriesDone++;
                continue;
            }
            run.metrics().bulkSent(run.job().name(), run.job().model(), Duration.ofNanos(System.nanoTime() - start),
                    pending.stream().mapToLong(BulkAction::bytes).sum());
            if (outcome.failures().isEmpty()) {
                return acknowledged + pending.size();
            }
            Set<String> retryable = outcome.failures().stream()
                    .filter(f -> RetryPolicy.isRetryableItemStatus(f.status()))
                    .map(BulkOutcome.ItemFailure::id).collect(Collectors.toSet());
            int rejected = 0;
            for (BulkOutcome.ItemFailure failure : outcome.failures()) {
                if (retryable.contains(failure.id())) {
                    continue;
                }
                rejected++;
                if (failure.status() == 401 || failure.status() == 403) {
                    throw new FatalIndexException(failure.status(), "Elasticsearch refused the request: " + failure.reason(), null);
                }
                run.rejectOnWrite(failure.id(), RejectionStage.BULK,
                        RejectionConstants.HTTP_STATUS_PREFIX + failure.status() + " " + failure.type() + ": " + failure.reason(), skipLimit);
            }
            acknowledged += pending.size() - retryable.size() - rejected;
            if (retryable.isEmpty()) {
                return acknowledged;
            }
            if (!retry.canRetry(retriesDone)) {
                throw new TransientIndexException(429, retryable.size() + " documents still refused after " + retriesDone
                        + " retries", null);
            }
            pending = pending.stream().filter(a -> retryable.contains(a.id())).toList();
            pause(retriesDone, pending.size(), "item-level 429/503");
            retriesDone++;
        }
    }

    private void pause(int retriesDone, int items, String why) {
        Duration delay = retry.delay(retriesDone);
        run.metrics().bulkRetried(run.job().name(), run.job().model(), items);
        LOG.warn("retry {} in {} ms for {} actions ({})", retriesDone + 1, delay.toMillis(), items, why);
        try {
            sleeper.sleep(delay);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new FatalIndexException(0, "interrupted while waiting to retry", e);
        }
    }
}
