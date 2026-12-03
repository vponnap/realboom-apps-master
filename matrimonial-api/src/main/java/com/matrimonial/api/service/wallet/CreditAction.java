package com.matrimonial.api.service.wallet;

/** Matrimony actions paid for with RealBoom wallet credits; the reference type is what the wallet journal records. */
public enum CreditAction {
    CONTACT_REVEAL("MATRIMONY_CONTACT_REVEAL"),
    EXTRA_INTEREST("MATRIMONY_EXTRA_INTEREST"),
    PROFILE_BOOST("MATRIMONY_PROFILE_BOOST");

    private final String referenceType;

    CreditAction(String referenceType) {
        this.referenceType = referenceType;
    }

    public String referenceType() {
        return referenceType;
    }
}
