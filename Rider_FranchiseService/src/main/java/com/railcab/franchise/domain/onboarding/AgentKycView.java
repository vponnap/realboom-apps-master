package com.railcab.franchise.domain.onboarding;

import java.util.List;

/**
 * An agent's KYC at a glance: VERIFIED when an identity proof has been verified, PENDING when documents are waiting or were rejected,
 * NONE when there are none. The document numbers are masked.
 */
public record AgentKycView(String memberId, String status, List<KycDocument> documents) {

    public static final String NONE = "NONE";
    public static final String PENDING = "PENDING";
    public static final String VERIFIED = "VERIFIED";

    /** The status of a set of documents. */
    public static String statusOf(boolean anyDocument, boolean identityVerified) {
        return identityVerified ? VERIFIED : anyDocument ? PENDING : NONE;
    }
}
