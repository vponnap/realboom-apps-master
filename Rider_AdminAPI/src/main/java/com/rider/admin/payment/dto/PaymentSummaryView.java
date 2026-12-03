package com.rider.admin.payment.dto;

import com.rider.admin.shared.money.Money;

/** Dashboard totals for the admin payments tab; field names follow AdminWeb's PaymentDashboardSummary. */
public record PaymentSummaryView(
        long totalTransactions,
        long successCount,
        long failedCount,
        long pendingCount,
        Money totalAmount,
        Money successAmount,
        Money refundedAmount,
        /** successCount / totalTransactions, 0..1. */
        double successRate
) {
}
