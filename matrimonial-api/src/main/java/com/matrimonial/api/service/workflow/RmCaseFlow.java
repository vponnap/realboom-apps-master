package com.matrimonial.api.service.workflow;

import com.matrimonial.api.config.WorkflowProperties;
import org.springframework.stereotype.Service;

/**
 * Opens a relationship-manager case in the workflow service, which allocates it to a manager by the configured policy
 * and reports the manager back (see {@link RmCaseDecisionHandler}).
 */
@Service
public class RmCaseFlow {

    private final ReviewFlowStarter starter;

    public RmCaseFlow(WorkflowProperties properties, WorkflowClient workflow) {
        this.starter = new ReviewFlowStarter(properties, workflow);
    }

    /** @return true when a case ticket was opened for the member's profile */
    public boolean open(String profileId) {
        return starter.start(WorkflowConstants.RM_CASE_PROCESS, WorkflowConstants.SUBJECT_RM_CASE, profileId);
    }
}
