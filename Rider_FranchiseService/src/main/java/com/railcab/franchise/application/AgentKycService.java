package com.railcab.franchise.application;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.onboarding.AgentKycStore;
import com.railcab.franchise.domain.onboarding.AgentKycView;
import com.railcab.franchise.domain.onboarding.KycDocument;
import com.railcab.franchise.domain.onboarding.KycDocumentDraft;
import com.railcab.franchise.domain.onboarding.OnboardingRules;
import com.railcab.franchise.domain.onboarding.Review;
import com.railcab.franchise.domain.onboarding.ReviewStatus;

/**
 * KYC of agents. An administrator, or the owner of the franchise, adds an agent's documents (the file is in the document service
 * already); only an administrator verifies or rejects them. An agent is VERIFIED once an identity proof of theirs is verified. The
 * document numbers are always masked. Every call is limited to one organization, and the agent must be an active agent of the franchise.
 */
@Service
public class AgentKycService {

    /** Most documents one agent may have. */
    static final int MAX_DOCUMENTS_PER_AGENT = 10;
    private static final String AGENT_NOT_FOUND = "Agent not found: ";

    private final FranchiseStore franchises;
    private final AgentKycStore store;
    private final Clock clock;

    public AgentKycService(FranchiseStore franchises, AgentKycStore store, Clock clock) {
        this.franchises = franchises;
        this.store = store;
        this.clock = clock;
    }

    /** The agent's documents (numbers masked) and where their KYC stands. */
    public AgentKycView view(String tenantId, String callerUserId, String franchiseId, String memberId, boolean ownerOnly) {
        requireAgent(tenantId, callerUserId, franchiseId, memberId, ownerOnly);
        return read(tenantId, memberId);
    }

    /** Records a document as SUBMITTED. */
    public AgentKycView submit(String tenantId, String callerUserId, String franchiseId, String memberId, KycDocumentDraft draft,
                               boolean ownerOnly) {
        requireAgent(tenantId, callerUserId, franchiseId, memberId, ownerOnly);
        KycDocument document = OnboardingRules.document(draft, UUID.randomUUID().toString(), callerUserId, clock.instant());
        if (store.countDocuments(tenantId, memberId) >= MAX_DOCUMENTS_PER_AGENT) {
            throw FranchiseException.conflict("An agent can have at most " + MAX_DOCUMENTS_PER_AGENT + " KYC documents");
        }
        store.insert(tenantId, franchiseId, memberId, document);
        return read(tenantId, memberId);
    }

    /** Verifies or rejects a document (administrators); a reason is required to reject. */
    public AgentKycView review(String tenantId, String actorUserId, String franchiseId, String memberId, String documentId, String decision,
                               String reason) {
        requireAgent(tenantId, actorUserId, franchiseId, memberId, false);
        Review review = OnboardingRules.review(decision, reason);
        if (!store.review(tenantId, memberId, documentId, review.result(), review.reason(), actorUserId, clock.instant())) {
            throw FranchiseException.notFound("Document not found: " + documentId);
        }
        return read(tenantId, memberId);
    }

    /** The KYC status of a person across their agent memberships: VERIFIED, PENDING or NONE (for other services). */
    public String statusOf(String tenantId, String userId) {
        AgentKycStore.Summary summary = store.summaryOfUser(tenantId, userId);
        return AgentKycView.statusOf(summary.anyDocument(), summary.identityVerified());
    }

    private AgentKycView read(String tenantId, String memberId) {
        List<KycDocument> documents = store.documents(tenantId, memberId);
        boolean verified = documents.stream().anyMatch(d -> d.type() == com.railcab.franchise.domain.onboarding.KycDocumentType.IDENTITY_PROOF
                && d.status() == ReviewStatus.VERIFIED);
        return new AgentKycView(memberId, AgentKycView.statusOf(!documents.isEmpty(), verified),
                documents.stream().map(KycDocument::masked).toList());
    }

    /** The franchise exists in the organization, the caller may act on it (the owner when {@code ownerOnly}), and the agent is its own. */
    private void requireAgent(String tenantId, String callerUserId, String franchiseId, String memberId, boolean ownerOnly) {
        FranchiseView franchise = franchises.findAnyStatus(tenantId, franchiseId)
                .orElseThrow(() -> FranchiseException.notFound("Franchise not found: " + franchiseId));
        if (ownerOnly && !franchise.ownerUserId().equals(callerUserId)) {
            throw FranchiseException.notFound("Franchise not found: " + franchiseId);
        }
        if (!store.memberInFranchise(tenantId, franchise.unitId(), memberId)) {
            throw FranchiseException.notFound(AGENT_NOT_FOUND + memberId);
        }
    }
}
