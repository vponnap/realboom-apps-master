package com.matrimonial.api.service.franchise;

/**
 * Tells the attribution owner (Rider_FranchiseService) who brought a customer in. Never throws and never blocks the sign-up or the
 * agent's request that triggered it: a call that fails is logged, and {@code scripts/franchise-ledger/backfill-attribution.mjs}
 * (idempotent) copies anything missed.
 */
public interface CustomerAttributionWriter {

    /** Does nothing; for wiring without the franchise service (tests, older constructors). */
    CustomerAttributionWriter NONE = new CustomerAttributionWriter() {
        @Override
        public void agentAddedCustomer(String tenantId, String customerUserId, String franchiseId, String agentUserId) {
        }

        @Override
        public void customerSignedUp(String tenantId, String customerUserId, String franchiseId, String referrerUserId) {
        }
    };

    /** An agent added the customer (in the franchise, when they chose one). */
    void agentAddedCustomer(String tenantId, String customerUserId, String franchiseId, String agentUserId);

    /** The customer signed up with a franchise code and/or someone's referral code; nothing is sent when neither is given. */
    void customerSignedUp(String tenantId, String customerUserId, String franchiseId, String referrerUserId);
}
