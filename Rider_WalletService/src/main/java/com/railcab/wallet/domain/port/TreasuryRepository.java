package com.railcab.wallet.domain.port;

import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.TreasuryBalance;
import com.railcab.wallet.domain.model.TreasuryEntry;

import java.time.Instant;
import java.util.List;

/** The issuing budget of an organization, per app. */
public interface TreasuryRepository {

    /** How a {@link #spend} ended. */
    enum Spend {
        /** The app has no budget, so nothing is limited. */
        NOT_MANAGED,
        /** The amount was taken from the budget. */
        SPENT,
        /** The budget is too small. */
        INSUFFICIENT
    }

    /** Budgets of the organization. */
    List<TreasuryBalance> balances(String tenantId);

    /** Movements of the organization, newest first. */
    List<TreasuryEntry> entries(String tenantId, int limit);

    /**
     * Changes the budget of an app (creating it on the first allocation). A repeat of the same reference changes nothing.
     *
     * @param increase true to add, false to remove
     * @return the balance after, or empty when the budget would go below zero
     */
    java.util.Optional<Money> change(String tenantId, String appCode, Money amount, boolean increase, String actor, String note,
                                     String reference, Instant at);

    /** Takes {@code amount} from the budget of an app, if it has one. The same reference is taken once. */
    Spend spend(String tenantId, String appCode, Money amount, String actor, String reference, Instant at);
}
