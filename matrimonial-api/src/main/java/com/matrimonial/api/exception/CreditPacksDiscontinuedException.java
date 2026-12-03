package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** Matrimony credit packs and counters are retired: Rider_WalletService is the only source of credits. */
public class CreditPacksDiscontinuedException extends ApiException {

    public static final String ERROR_CODE = "CREDIT_PACKS_DISCONTINUED";
    public static final String MESSAGE = "Credits are managed in the RealBoom wallet";

    public CreditPacksDiscontinuedException() {
        super(HttpStatus.GONE, ERROR_CODE, MESSAGE);
    }
}
