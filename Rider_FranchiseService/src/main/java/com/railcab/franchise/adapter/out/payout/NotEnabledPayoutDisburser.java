package com.railcab.franchise.adapter.out.payout;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.railcab.franchise.domain.payout.PayoutDisburser;
import com.railcab.franchise.domain.payout.PayoutRequest;

/**
 * The only {@link PayoutDisburser} for now: there is no payment gateway adapter yet, so nothing is sent and the approval stays a
 * recorded decision. It never throws; the gateway and wallet payout is a later phase.
 */
public class NotEnabledPayoutDisburser implements PayoutDisburser {

    private static final Logger log = LoggerFactory.getLogger(NotEnabledPayoutDisburser.class);

    @Override
    public Outcome disburse(PayoutRequest approved) {
        log.info("franchise.payout.not-enabled payoutId={} tenantId={}", approved.id(), approved.tenantId());
        return Outcome.NOT_ENABLED;
    }
}
