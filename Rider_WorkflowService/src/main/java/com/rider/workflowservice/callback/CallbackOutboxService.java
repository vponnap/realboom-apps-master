package com.rider.workflowservice.callback;

import com.rider.workflowservice.security.AuthPrincipal;
import com.rider.workflowservice.security.TenantAccess;
import com.rider.workflowservice.service.SchedulerLock;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executor;

/**
 * The end-of-flow callback outbox. {@link #enqueue} saves the callback inside the transaction that completes the
 * process instance (so the decision cannot be lost) and, once that transaction commits, delivers it on a background
 * thread. A callback that could not be delivered is retried by {@link CallbackOutboxJob} with doubling waits, up to
 * {@code workflow.callbacks.max-attempts}; after that it is FAILED, which is visible through the API and an ERROR log.
 * The owner de-duplicates by the {@code Idempotency-Key} (instance id and decision), so a repeat is harmless.
 */
@Slf4j
@Service
public class CallbackOutboxService {

    private final CallbackRepository repository;
    private final CallbackDeliveryClient client;
    private final Executor executor;
    private final SchedulerLock lock;
    private final int maxAttempts;
    private final long intervalMillis;

    public CallbackOutboxService(CallbackRepository repository, CallbackDeliveryClient client,
                                 @Qualifier("callbackExecutor") Executor executor, SchedulerLock lock,
                                 @Value("${workflow.callbacks.max-attempts:6}") int maxAttempts,
                                 @Value("${workflow.callbacks.interval-ms:60000}") long intervalMillis) {
        this.repository = repository;
        this.client = client;
        this.executor = executor;
        this.lock = lock;
        this.maxAttempts = Math.max(maxAttempts, 1);
        this.intervalMillis = Math.max(intervalMillis, 1000);
    }

    /** What the owner uses to recognise a repeated delivery: the instance and how it ended. */
    public static String idempotencyKey(String instanceId, Object decision) {
        return instanceId + ":" + (decision == null || decision.toString().isBlank() ? "NONE" : decision.toString().trim());
    }

    /**
     * Saves the callback in the caller's transaction and arranges delivery for after it commits. Without a transaction
     * (nothing to wait for) delivery is started straight away. A database failure propagates, rolling back the
     * completion rather than finishing a review whose decision nobody will hear about.
     *
     * @return the id of the saved callback
     */
    public String enqueue(String instanceId, Object decision, String callbackUrl, String payloadJson, String correlationId) {
        return enqueue(instanceId, decision, callbackUrl, payloadJson, correlationId, null);
    }

    /** As above, stamping the callback with the organization of the request it reports on (null = none). */
    public String enqueue(String instanceId, Object decision, String callbackUrl, String payloadJson, String correlationId,
                          String tenantId) {
        String id = UUID.randomUUID().toString();
        repository.insert(new CallbackRecord(id, instanceId, idempotencyKey(instanceId, decision), callbackUrl, payloadJson,
                CallbackConstants.STATUS_PENDING, 0, null, null, new Date(), null,
                tenantId == null || tenantId.isBlank() ? null : tenantId.trim()));
        Runnable deliver = () -> {
            try {
                executor.execute(() -> deliverSafely(id, correlationId));
            } catch (RuntimeException e) {
                // Pool full or shut down: the row is saved, the retry job delivers it.
                log.warn("workflow.callback.not-scheduled id={} reason={}", id, e.getClass().getSimpleName());
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deliver.run();
                }
            });
        } else {
            deliver.run();
        }
        return id;
    }

    private void deliverSafely(String id, String correlationId) {
        try {
            attempt(id, correlationId);
        } catch (RuntimeException e) {
            // The row stays PENDING with its claim; the job picks it up once the claim runs out.
            log.warn("workflow.callback.attempt-error id={} reason={}", id, e.getClass().getSimpleName());
        }
    }

    /**
     * One delivery attempt. Does nothing unless the callback is PENDING, due and has attempts left; the row is claimed
     * first, so it is never in flight twice. The HTTP call runs outside any transaction.
     *
     * @return the callback as it is after the attempt, or empty when it does not exist
     */
    public java.util.Optional<CallbackRecord> attempt(String id, String correlationId) {
        Date now = new Date();
        if (!repository.claim(id, now, new Date(now.getTime() + CallbackConstants.CLAIM_MILLIS), maxAttempts)) {
            return repository.find(id);
        }
        CallbackRecord record = repository.find(id).orElse(null);
        if (record == null) {
            return java.util.Optional.empty();
        }
        CallbackDeliveryClient.DeliveryResult result;
        try {
            result = client.deliver(record.callbackUrl(), record.idempotencyKey(), record.payloadJson(), correlationId);
        } catch (RuntimeException e) {
            result = CallbackDeliveryClient.DeliveryResult.failed("Delivery call failed (" + e.getClass().getSimpleName() + ")");
        }
        if (result.delivered()) {
            if (repository.markDelivered(id, new Date())) {
                log.info("workflow.callback.delivered id={} instance={} attempts={}", id, record.instanceId(), record.attempts());
            }
        } else {
            String reason = truncate(result.detail() == null ? "Delivery failed" : result.detail());
            boolean last = record.attempts() >= maxAttempts;
            if (last) {
                if (repository.markFailed(id, reason)) {
                    log.error("workflow.callback.failed id={} instance={} attempts={} reason={} -- the owner was never told this decision",
                            id, record.instanceId(), record.attempts(), reason);
                }
            } else if (repository.markRetry(id, reason, new Date(now.getTime() + backoffMillis(record.attempts())))) {
                log.warn("workflow.callback.retry id={} instance={} attempt={}/{} reason={}",
                        id, record.instanceId(), record.attempts(), maxAttempts, reason);
            }
        }
        return repository.find(id);
    }

    /**
     * One run of the retry job: gives up on callbacks that died mid-attempt on their last try, then attempts every one
     * that is due. Only one instance of the service runs it at a time.
     *
     * @return how many attempts were made (0 also when another instance holds the lease)
     */
    public int processDue() {
        if (!lock.tryAcquire(CallbackConstants.JOB_LOCK, CallbackConstants.JOB_LOCK_LEASE_MILLIS)) {
            return 0;
        }
        try {
            int abandoned = repository.failAbandoned(new Date(), maxAttempts);
            if (abandoned > 0) {
                log.error("workflow.callback.abandoned count={}", abandoned);
            }
            int attempted = 0;
            for (String id : repository.dueIds(new Date(), maxAttempts, CallbackConstants.JOB_BATCH)) {
                try {
                    attempt(id, null);
                    attempted++;
                } catch (RuntimeException e) {
                    log.warn("workflow.callback.job-error id={} reason={}", id, e.getClass().getSimpleName());
                }
            }
            return attempted;
        } finally {
            lock.release(CallbackConstants.JOB_LOCK);
        }
    }

    /** The callbacks that ran out of attempts, newest first. */
    public List<CallbackRecord> failed(int limit) {
        return failed(limit, null);
    }

    /** As above, only those of the organizations the caller may reach (null caller = all). */
    public List<CallbackRecord> failed(int limit, AuthPrincipal caller) {
        return repository.findByStatus(CallbackConstants.STATUS_FAILED, Math.max(1, Math.min(limit, 200)), TenantAccess.scopeOf(caller));
    }

    /** Wait before the next try after attempt number {@code attempt} failed: the interval, doubled each time, at most a day. */
    long backoffMillis(int attempt) {
        long factor = 1L << Math.min(Math.max(attempt - 1, 0), 20);
        return Math.min(intervalMillis * factor, CallbackConstants.MAX_BACKOFF_MILLIS);
    }

    private static String truncate(String value) {
        return value.length() <= CallbackConstants.MAX_ERROR ? value : value.substring(0, CallbackConstants.MAX_ERROR);
    }
}
