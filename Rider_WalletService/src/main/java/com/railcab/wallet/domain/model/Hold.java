package com.railcab.wallet.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * A reservation of credits for a consumption whose final amount is not known yet (design section 5.7).
 *
 * @param id                hold id
 * @param tenantId          tenant
 * @param customerAccountId CUSTOMER_WALLET account the credits were taken from
 * @param userId            customer
 * @param appCode           app that holds the credits
 * @param referenceType     caller reference type, e.g. {@code RIDE}
 * @param referenceId       caller reference id
 * @param amount            held amount
 * @param capturedAmount    amount captured (zero until captured)
 * @param status            OPEN, CAPTURED or RELEASED
 * @param expiresAt         when the expiry job releases it
 * @param holdJournalId     HOLD journal
 * @param closeJournalId    HOLD_CAPTURE or HOLD_RELEASE journal
 * @param createdAt         creation time
 */
public record Hold(UUID id, String tenantId, UUID customerAccountId, String userId, String appCode,
                   String referenceType, String referenceId, Money amount, Money capturedAmount, HoldStatus status,
                   Instant expiresAt, UUID holdJournalId, UUID closeJournalId, Instant createdAt) {

    /** @return a closed copy */
    public Hold close(HoldStatus newStatus, Money captured, UUID closingJournalId) {
        return new Hold(id, tenantId, customerAccountId, userId, appCode, referenceType, referenceId, amount, captured,
                newStatus, expiresAt, holdJournalId, closingJournalId, createdAt);
    }
}
