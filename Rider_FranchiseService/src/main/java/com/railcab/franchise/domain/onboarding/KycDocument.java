package com.railcab.franchise.domain.onboarding;

import java.time.Instant;

/**
 * One KYC document of a franchise: the file lives in the document service ({@code dmsDocumentId}); this keeps what it is, its
 * number, and where it stands in the review. {@code reviewedBy}/{@code reviewedAt}/{@code rejectReason} are null until reviewed.
 */
public record KycDocument(String id, KycDocumentType type, String number, String dmsDocumentId, String fileName, String contentType,
                          ReviewStatus status, String rejectReason, String submittedBy, Instant submittedAt, String reviewedBy,
                          Instant reviewedAt) {

    /** The same document with its number masked to its last characters (what every response and audit record shows). */
    public KycDocument masked() {
        return new KycDocument(id, type, OnboardingMasks.kycNumber(number), dmsDocumentId, fileName, contentType, status, rejectReason,
                submittedBy, submittedAt, reviewedBy, reviewedAt);
    }
}
