package com.railcab.franchise.domain.fee;

/** What a percentage fee is taken of. A closed list: the caller of the calculator supplies the amount that name stands for. */
public enum PercentageBase {
    GROSS_SUBSCRIPTION,
    BASE_AFTER_GST,
    MATRIMONY_SUCCESS_FEE,
    FRANCHISE_FEE,
    PAYOUT_AMOUNT
}
