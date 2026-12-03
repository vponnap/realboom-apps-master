package com.rider.driverearningsservice.payout.dto;

import com.rider.driverearningsservice.payout.PayoutConstants;
import com.rider.driverearningsservice.payout.entity.DriverPayoutEntity;

import com.rider.driverearningsservice.shared.money.Money;
import com.rider.driverearningsservice.shared.money.MoneyDefaults;

/**
 * Ported field shape from Rider_BookingsAPI's DriverPayoutResponse. accountNumber is masked; {@code requestedAmount} is
 * {@code {code, value}} in the currency stored with the payout.
 */
public record DriverPayoutResponse(
        String id,
        String driverId,
        Money requestedAmount,
        String status,
        String accountNumber,
        String bankName,
        String utrNumber,
        String adminNotes,
        String requestedAt,
        String processedAt
) {
    public static DriverPayoutResponse from(DriverPayoutEntity payout) {
        return new DriverPayoutResponse(
                payout.getId(),
                payout.getDriverId(),
                Money.ofNullable(payout.getRequestedAmount(), payout.getRequestedAmountCurrency() != null
                        ? payout.getRequestedAmountCurrency() : MoneyDefaults.currency()),
                payout.getStatus(),
                maskAccountNumber(payout.getAccountNumber()),
                payout.getBankName(),
                payout.getUtrNumber(),
                payout.getAdminNotes(),
                payout.getRequestedAt() != null ? payout.getRequestedAt().toString() : null,
                payout.getProcessedAt() != null ? payout.getProcessedAt().toString() : null
        );
    }

    /** Ported masking: all but the last 4 digits replaced with "****". */
    private static String maskAccountNumber(String accountNumber) {
        if (accountNumber == null || accountNumber.length() < PayoutConstants.ACCOUNT_VISIBLE_DIGITS) {
            return accountNumber;
        }
        return PayoutConstants.ACCOUNT_MASK
                + accountNumber.substring(accountNumber.length() - PayoutConstants.ACCOUNT_VISIBLE_DIGITS);
    }
}
