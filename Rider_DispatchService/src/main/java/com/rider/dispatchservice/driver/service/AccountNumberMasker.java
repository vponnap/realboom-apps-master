package com.rider.dispatchservice.driver.service;

import com.rider.dispatchservice.driver.DriverValidationConstants;
import com.rider.dispatchservice.driver.dto.PayoutAccountResponse;
import com.rider.dispatchservice.driver.model.DriverPayoutAccountEntity;

/** Hides a bank account number for display and maps a stored payout account to its masked response. */
public final class AccountNumberMasker {

    private AccountNumberMasker() {
    }

    /** All but the last four characters replaced by X ("123456781234" -> "XXXXXXXX1234"); a short value is fully masked. */
    public static String mask(String accountNumber) {
        if (accountNumber == null || accountNumber.isEmpty()) {
            return accountNumber;
        }
        int visible = accountNumber.length() > DriverValidationConstants.ACCOUNT_VISIBLE_DIGITS
                ? DriverValidationConstants.ACCOUNT_VISIBLE_DIGITS : 0;
        int hidden = accountNumber.length() - visible;
        return String.valueOf(DriverValidationConstants.ACCOUNT_MASK_CHAR).repeat(hidden)
                + accountNumber.substring(hidden);
    }

    /** The last four characters, or null when the value is not longer than four. */
    public static String last4(String accountNumber) {
        if (accountNumber == null || accountNumber.length() <= DriverValidationConstants.ACCOUNT_VISIBLE_DIGITS) {
            return null;
        }
        return accountNumber.substring(accountNumber.length() - DriverValidationConstants.ACCOUNT_VISIBLE_DIGITS);
    }

    /** The response for a stored account, never carrying the full account number. */
    public static PayoutAccountResponse toResponse(DriverPayoutAccountEntity account) {
        return PayoutAccountResponse.builder()
                .accountHolderName(account.getAccountHolderName())
                .accountNumberMasked(mask(account.getAccountNumber()))
                .accountNumberLast4(last4(account.getAccountNumber()))
                .ifscCode(account.getIfscCode())
                .bankName(account.getBankName())
                .upiId(account.getUpiId())
                .updatedAt(account.getUpdatedAt())
                .build();
    }
}
