package com.rider.dispatchservice.driver.dto;

import lombok.Builder;
import lombok.Value;

import java.time.LocalDateTime;

/** A driver's payout bank account as shown to callers: the account number is always masked; the UPI id is not. */
@Value
@Builder
public class PayoutAccountResponse {
    String accountHolderName;
    /** All but the last four digits replaced by X, e.g. {@code XXXXXX1234}. */
    String accountNumberMasked;
    String accountNumberLast4;
    String ifscCode;
    String bankName;
    /** The driver's UPI id, unmasked (a UPI id is meant to be shared); null when none is set. */
    String upiId;
    LocalDateTime updatedAt;
}
