package com.rider.driverearningsservice.payout.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.rider.driverearningsservice.payout.PayoutConstants;
import com.rider.driverearningsservice.shared.money.Money;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/**
 * Bank details are supplied fresh on every request rather than looked up from a stored
 * driver profile — see DriverPayoutEntity's javadoc for why no service currently exposes
 * that lookup. {@code requestedAmount} is {@code {code, value}} (a legacy bare number is read in the deployment currency);
 * an unknown currency or too many decimals is refused with 400 while reading the body.
 */
public record DriverPayoutRequest(
        @NotNull Money requestedAmount,
        @NotBlank String accountHolderName,
        @NotBlank String accountNumber,
        @NotBlank String ifscCode,
        @NotBlank String bankName
) {

    /** The smallest payout ({@link PayoutConstants#MIN_PAYOUT_AMOUNT}); a missing amount is reported by {@code @NotNull}. */
    @JsonIgnore
    @AssertTrue(message = PayoutConstants.MIN_PAYOUT_AMOUNT_MESSAGE)
    public boolean isRequestedAmountAtLeastMinimum() {
        return requestedAmount == null || requestedAmount.value().compareTo(new BigDecimal(PayoutConstants.MIN_PAYOUT_AMOUNT)) >= 0;
    }
}
