package com.rider.driverearningsservice.payout.dto;

import com.rider.driverearningsservice.payout.PayoutConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Staff decision on a payout: COMPLETED (sent to the bank, with its reference) or REJECTED, with an optional note. */
public record ProcessPayoutRequest(
        @NotBlank String status,
        @Size(max = PayoutConstants.MAX_UTR) String utrNumber,
        @Size(max = PayoutConstants.MAX_ADMIN_NOTE) String note) {
}
