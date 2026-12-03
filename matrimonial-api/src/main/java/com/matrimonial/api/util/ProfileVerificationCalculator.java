package com.matrimonial.api.util;

import com.matrimonial.api.domain.DomainEnums;

public final class ProfileVerificationCalculator {

    private ProfileVerificationCalculator() {
    }

    /**
     * The trust level from the two things a profile is verified by: the email and at least one verified photo. A mobile
     * number is no longer part of it (it can still be verified, but nothing waits for it).
     */
    public static DomainEnums.ProfileVerificationLevel level(boolean emailVerified, boolean photoVerified) {
        int verifiedCount = (emailVerified ? 1 : 0) + (photoVerified ? 1 : 0);
        if (verifiedCount == 0) {
            return DomainEnums.ProfileVerificationLevel.UNVERIFIED;
        }
        if (verifiedCount == 2) {
            return DomainEnums.ProfileVerificationLevel.FULLY_VERIFIED;
        }
        return DomainEnums.ProfileVerificationLevel.PARTIALLY_VERIFIED;
    }
}
