package com.railcab.franchise.domain.commission;

/** When a member earns the cashback line of a plan. */
public enum CashbackCondition {
    /** Always earned. */
    ALWAYS,
    /** Earned only when the payment says the member was active that day; otherwise it goes to the plan's unearned-cashback party. */
    ACTIVE_DAY
}
