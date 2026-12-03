package com.railcab.wallet.application;

import com.railcab.wallet.domain.port.OutboxRepository;
import com.railcab.wallet.domain.model.OutboxEvent;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;

import static com.railcab.wallet.application.WalletApplicationConstants.*;

/**
 * Domain audit of admin business actions that are not journals (credit limit, freeze, rule, app and link
 * changes): writes a {@code wallet-admin-action} outbox event with before/after in the caller's transaction.
 * Admin journals (grant, float top-up, adjustment, reversal) carry reason and before/after in their metadata
 * instead. Plain access logging is the gateway's job and is not repeated here.
 */
@Component
public class AdminAuditRecorder {

    private final OutboxRepository outbox;
    private final Clock clock;

    public AdminAuditRecorder(OutboxRepository outbox, Clock clock) {
        this.outbox = outbox;
        this.clock = clock;
    }

    /**
     * Records one admin action. Must run inside the transaction that makes the change.
     *
     * @param caller        admin
     * @param action        action name
     * @param targetType    kind of object changed
     * @param targetId      id of the object changed
     * @param before        state before (no secrets), may be null for a creation
     * @param after         state after
     * @param reason        reason given by the admin
     * @param correlationId request correlation id
     */
    public void record(CallerIdentity caller, String action, String targetType, String targetId,
                       Map<String, Object> before, Map<String, Object> after, String reason, String correlationId) {
        var now = clock.instant();
        Map<String, Object> payload = Metadata.of(
                KEY_SOURCE_SERVICE, SOURCE_SERVICE,
                KEY_EVENT_CODE, action,
                KEY_ACTION, action,
                KEY_TARGET_TYPE, targetType,
                KEY_TARGET_ID, targetId,
                KEY_ACTOR_USER_ID, caller.userId(),
                KEY_ACTOR_ROLE, caller.role(),
                KEY_BEFORE, before,
                KEY_AFTER, after,
                KEY_REASON, reason,
                KEY_CORRELATION_ID, correlationId,
                KEY_OCCURRED_AT, now.toString());
        outbox.append(new OutboxEvent(UUID.randomUUID(), EVENT_ADMIN_ACTION, targetId, targetId, payload, now));
    }
}
