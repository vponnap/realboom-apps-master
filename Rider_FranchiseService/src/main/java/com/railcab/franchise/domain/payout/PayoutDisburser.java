package com.railcab.franchise.domain.payout;

/**
 * Port to the thing that really pays an approved request (the payment gateway through the wallet). It does not exist yet: the
 * only adapter says "not enabled", and approval just records the decision.
 */
public interface PayoutDisburser {

    /** What came of handing a request over for payment. */
    enum Outcome {
        /** Nothing was sent: disbursement is not available. */
        NOT_ENABLED,
        /** Handed over for payment. */
        SUBMITTED
    }

    /** Hands an approved request over for payment; never throws for "not available". */
    Outcome disburse(PayoutRequest approved);
}
