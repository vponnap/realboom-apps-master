package com.rider.workflowservice.callback;

import java.util.Date;

/** One saved end-of-flow callback and how its delivery is going. {@code tenantId} is the organization of the request it reports on (null = none). */
public record CallbackRecord(
        String id,
        String instanceId,
        String idempotencyKey,
        String callbackUrl,
        String payloadJson,
        String status,
        int attempts,
        Date nextAttemptAt,
        String lastError,
        Date createdAt,
        Date deliveredAt,
        String tenantId) {
}
