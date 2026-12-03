package com.matrimonial.api.service.workflow;

import com.matrimonial.api.exception.PhotoNotFoundException;
import com.matrimonial.api.service.ops.PhotoVerificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Applies a moderator's decision from the {@code matrimony-photo-verification} flow. Idempotent: a photo that is no
 * longer waiting (verified, removed by its owner, or already rejected) is left as it is.
 */
@Component
public class PhotoVerificationDecisionHandler implements WorkflowDecisionHandler {

    private static final Logger log = LoggerFactory.getLogger(PhotoVerificationDecisionHandler.class);

    private final PhotoVerificationService photos;

    public PhotoVerificationDecisionHandler(PhotoVerificationService photos) {
        this.photos = photos;
    }

    @Override
    public String subjectType() {
        return WorkflowConstants.SUBJECT_PHOTO_VERIFICATION;
    }

    @Override
    public void apply(WorkflowDecision decision) {
        String photoId = decision.subjectId();
        if (photoId == null || !photos.isAwaitingVerification(photoId)) {
            log.info("workflow.photo-verification.nothing-to-do instance={} photo={}", decision.instanceId(), photoId);
            return;
        }
        String reviewer = text(decision.variables().get(WorkflowConstants.VAR_DECIDED_BY), WorkflowConstants.FALLBACK_REVIEWER);
        String reason = text(decision.variables().get(WorkflowConstants.VAR_REASON), null);
        if (WorkflowConstants.DECISION_APPROVED.equals(decision.decision())) {
            photos.verify(reviewer, photoId);
        } else if (WorkflowConstants.DECISION_REJECTED.equals(decision.decision())) {
            try {
                photos.reject(photoId, reason != null ? reason : WorkflowConstants.DEFAULT_REJECTION_REASON);
            } catch (PhotoNotFoundException e) {
                log.info("workflow.photo-verification.already-removed photo={}", photoId);
            }
        } else {
            log.warn("workflow.photo-verification.unknown-decision instance={} decision={}", decision.instanceId(), decision.decision());
        }
    }

    private static String text(Object value, String fallback) {
        return value instanceof String s && !s.isBlank() ? s : fallback;
    }
}
