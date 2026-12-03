package com.matrimonial.api.service.workflow;

import com.matrimonial.api.config.WorkflowProperties;
import org.springframework.stereotype.Service;

/**
 * Hands a profile that needs review to the workflow service, which tickets it, allocates it to a moderator and reports
 * the decision back (see {@link ProfileReviewDecisionHandler}). Never stops a profile from being created.
 */
@Service
public class ProfileReviewFlow {

    private final ReviewFlowStarter starter;

    public ProfileReviewFlow(WorkflowProperties properties, WorkflowClient workflow) {
        this.starter = new ReviewFlowStarter(properties, workflow);
    }

    /** @return true when a review ticket was opened for the profile */
    public boolean submit(String profileId) {
        return starter.start(WorkflowConstants.PROFILE_REVIEW_PROCESS, WorkflowConstants.SUBJECT_PROFILE_REVIEW, profileId);
    }
}
