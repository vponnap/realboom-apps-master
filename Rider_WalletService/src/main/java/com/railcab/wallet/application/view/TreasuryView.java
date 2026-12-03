package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;
import java.time.Instant;
import java.util.List;

/** The organization's issuing budgets and recent movements. */
public record TreasuryView(List<Budget> budgets, List<Movement> movements) {

    /** What may still be issued in one app. */
    public record Budget(String appCode, MoneyAmount balance, Instant updatedAt) {
    }

    /** One movement of the budget. */
    public record Movement(String appCode, String kind, MoneyAmount amount, MoneyAmount balanceAfter, String actor, String note, Instant createdAt) {
    }
}
