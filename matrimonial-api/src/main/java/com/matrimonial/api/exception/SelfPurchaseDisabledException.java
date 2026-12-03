package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** A customer tried to buy a plan themselves while plans are assigned by Ops or an agent (no payment gateway yet). */
public class SelfPurchaseDisabledException extends ApiException {
    public SelfPurchaseDisabledException() {
        super(HttpStatus.FORBIDDEN, "SELF_PURCHASE_DISABLED",
                "Plans cannot be bought online yet. Please contact your relationship manager or agent to subscribe.");
    }
}
