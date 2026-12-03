package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;
import com.railcab.wallet.domain.model.Hold;

/**
 * A hold (contract {@code HoldView}).
 *
 * @param holdId         id
 * @param userId         customer
 * @param appCode        app
 * @param amount         held amount
 * @param capturedAmount captured amount
 * @param status         OPEN, CAPTURED or RELEASED
 * @param referenceType  reference type
 * @param referenceId    reference id
 * @param expiresAt      expiry
 * @param holdJournalId  HOLD journal
 * @param closeJournalId capture or release journal, or null
 */
public record HoldView(String holdId, String userId, String appCode, MoneyAmount amount, MoneyAmount capturedAmount,
                       String status, String referenceType, String referenceId, String expiresAt,
                       String holdJournalId, String closeJournalId) {

    /** @return the view of a hold */
    public static HoldView of(Hold h) {
        return new HoldView(ViewFormat.id(h.id()), h.userId(), h.appCode(), ViewFormat.amount(h.amount()),
                ViewFormat.amount(h.capturedAmount()), h.status().name(), h.referenceType(), h.referenceId(),
                ViewFormat.time(h.expiresAt()), ViewFormat.id(h.holdJournalId()), ViewFormat.id(h.closeJournalId()));
    }
}
