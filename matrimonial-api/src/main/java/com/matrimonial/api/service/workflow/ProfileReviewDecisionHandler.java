package com.matrimonial.api.service.workflow;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.dto.ReviewDecisionRequest;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.service.ops.ProfileReviewService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Applies a moderator's decision from the {@code matrimony-profile-review} flow. Idempotent: a profile that is no
 * longer waiting for review (already decided in the workflow, or by hand in the old queue) is left as it is.
 */
@Component
public class ProfileReviewDecisionHandler implements WorkflowDecisionHandler {

    private static final Logger log = LoggerFactory.getLogger(ProfileReviewDecisionHandler.class);

    private final ProfileRepository profiles;
    private final ProfileReviewService reviews;

    public ProfileReviewDecisionHandler(ProfileRepository profiles, ProfileReviewService reviews) {
        this.profiles = profiles;
        this.reviews = reviews;
    }

    @Override
    public String subjectType() {
        return WorkflowConstants.SUBJECT_PROFILE_REVIEW;
    }

    @Override
    public void apply(WorkflowDecision decision) {
        Profile profile = decision.subjectId() == null ? null : profiles.findById(decision.subjectId()).orElse(null);
        if (profile == null) {
            log.warn("workflow.profile-review.profile-missing instance={} profile={}", decision.instanceId(), decision.subjectId());
            return;
        }
        if (profile.getReviewStatus() != DomainEnums.ReviewStatus.PENDING_REVIEW) {
            log.info("workflow.profile-review.already-decided profile={} status={}", profile.getId(), profile.getReviewStatus());
            return;
        }
        String reviewer = text(decision.variables().get(WorkflowConstants.VAR_DECIDED_BY), WorkflowConstants.FALLBACK_REVIEWER);
        String reason = text(decision.variables().get(WorkflowConstants.VAR_REASON), null);
        ReviewDecisionRequest request = new ReviewDecisionRequest();
        if (WorkflowConstants.DECISION_APPROVED.equals(decision.decision())) {
            request.setNotes(reason);
            reviews.approve(reviewer, profile.getId(), request);
        } else if (WorkflowConstants.DECISION_REJECTED.equals(decision.decision())) {
            request.setNotes(reason != null ? reason : WorkflowConstants.DEFAULT_REJECTION_REASON);
            reviews.reject(reviewer, profile.getId(), request);
        } else {
            log.warn("workflow.profile-review.unknown-decision instance={} decision={}", decision.instanceId(), decision.decision());
        }
    }

    private static String text(Object value, String fallback) {
        return value instanceof String s && !s.isBlank() ? s : fallback;
    }
}
