package com.matrimonial.api.service.workflow;

import com.matrimonial.api.config.WorkflowProperties;
import org.springframework.stereotype.Service;

/**
 * Hands an uploaded photo to the workflow service for moderation (see {@link PhotoVerificationDecisionHandler}).
 * Never stops an upload from succeeding.
 */
@Service
public class PhotoVerificationFlow {

    private final ReviewFlowStarter starter;

    public PhotoVerificationFlow(WorkflowProperties properties, WorkflowClient workflow) {
        this.starter = new ReviewFlowStarter(properties, workflow);
    }

    /** @return true when a verification ticket was opened for the photo */
    public boolean submit(String photoId) {
        return starter.start(WorkflowConstants.PHOTO_VERIFICATION_PROCESS, WorkflowConstants.SUBJECT_PHOTO_VERIFICATION, photoId);
    }
}
