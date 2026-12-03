package com.railcab.wallet.domain.model;

/**
 * A float account together with its terms, as read for the float summary and the below-alert list.
 *
 * @param account the AGENT_FLOAT account
 * @param terms   its terms, or null when none were ever set
 */
public record PartnerFloat(Account account, FloatTerms terms) {

    /** @return the alert threshold, or null */
    public Money alertThreshold() {
        return terms == null ? null : terms.alertThreshold();
    }

    /** @return how much of the credit limit is in use: minus the balance when it is below zero, else zero */
    public Money creditUsed() {
        return account.balance().lessThan(Money.ZERO) ? account.balance().negate() : Money.ZERO;
    }

    /** @return true when a threshold is set and the balance is below it */
    public boolean belowAlert() {
        Money threshold = alertThreshold();
        return threshold != null && account.balance().lessThan(threshold);
    }
}
