package com.railcab.franchise.domain.onboarding;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Port to the KYC documents of agents (franchise members); every call is limited to one organization. */
public interface AgentKycStore {

    /** What the documents of a person say: whether they have any, and whether an identity proof has been verified. */
    record Summary(boolean anyDocument, boolean identityVerified) {
    }

    /** True when the member is an active agent of the franchise. */
    boolean memberInFranchise(String tenantId, String franchiseId, String memberId);

    List<KycDocument> documents(String tenantId, String memberId);

    int countDocuments(String tenantId, String memberId);

    void insert(String tenantId, String franchiseId, String memberId, KycDocument document);

    Optional<KycDocument> document(String tenantId, String memberId, String documentId);

    /** Records the review of a document; false when the member has no such document. */
    boolean review(String tenantId, String memberId, String documentId, ReviewStatus status, String reason, String actorUserId, Instant now);

    /** The summary over every active membership of the user (a person may be an agent in several franchises). */
    Summary summaryOfUser(String tenantId, String userId);
}
