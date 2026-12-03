package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;
import com.railcab.wallet.domain.model.AccountStatus;
import com.railcab.wallet.domain.model.PartnerFloat;

/**
 * A partner's (or franchise agent's) prepaid float.
 *
 * @param userId           holder
 * @param accountId        float account id, null when the holder has no float yet
 * @param status           ACTIVE, FROZEN or CLOSED (ACTIVE when there is no account yet)
 * @param balance          prepaid balance; negative when the credit limit is in use
 * @param creditLimit      how far below zero the balance may go
 * @param available        balance plus credit limit: what can still be debited
 * @param creditUsed       credit in use: minus the balance when it is below zero, else 0.00
 * @param alertThreshold   minimum-balance alert threshold, or null
 * @param belowAlert       true when a threshold is set and the balance is below it
 * @param creditLimitSetBy admin who last set the credit limit, or null
 * @param creditLimitSetAt when the current limit took effect, or null
 * @param creditLimitReason the reason given
 * @param accountVersion   optimistic-lock version of the account
 */
public record PartnerFloatSummary(String userId, String accountId, String status, MoneyAmount balance, MoneyAmount creditLimit,
                                  MoneyAmount available, MoneyAmount creditUsed, MoneyAmount alertThreshold, boolean belowAlert,
                                  String creditLimitSetBy, String creditLimitSetAt, String creditLimitReason,
                                  long accountVersion) {

    private static final java.math.BigDecimal ZERO_VALUE = java.math.BigDecimal.ZERO;

    /** @return the summary of a holder who has no float account yet */
    public static PartnerFloatSummary none(String userId) {
        return new PartnerFloatSummary(userId, null, AccountStatus.ACTIVE.name(), ViewFormat.amount(ZERO_VALUE), ViewFormat.amount(ZERO_VALUE),
                ViewFormat.amount(ZERO_VALUE), ViewFormat.amount(ZERO_VALUE), null, false,
                null, null, null, 0);
    }

    /** @return the summary of a float */
    public static PartnerFloatSummary of(PartnerFloat f) {
        var a = f.account();
        var t = f.terms();
        return new PartnerFloatSummary(a.ownerId(), ViewFormat.id(a.id()), a.status().name(), ViewFormat.amount(a.balance()),
                ViewFormat.amount(a.creditLimit()), ViewFormat.amount(a.available()), ViewFormat.amount(f.creditUsed()),
                f.alertThreshold() == null ? null : ViewFormat.amount(f.alertThreshold()), f.belowAlert(),
                t == null ? null : t.creditLimitSetBy(), t == null ? null : ViewFormat.time(t.creditLimitSetAt()),
                t == null ? null : t.creditLimitReason(), a.version());
    }
}
