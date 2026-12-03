package com.railcab.franchise.domain.attribution;

/** How a customer came to be attributed to a franchise, agent or referrer. */
public enum AttributionSource {
    /** An agent added the customer. */
    AGENT_CREATED,
    /** The customer signed up with someone's referral code. */
    REFERRAL_CODE,
    /** The customer signed up with a franchise code. */
    FRANCHISE_CODE,
    /** Copied once from an application's own records. */
    BACKFILL
}
