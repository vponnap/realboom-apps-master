package com.matrimonial.api.service.workflow;

import com.matrimonial.api.service.ops.RmCaseService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Applies what the {@code matrimony-rm-case} flow reports: who the case was allocated to (recorded as the member's
 * relationship manager). Closing the case needs no change here - the assignment and the notes stay as the history.
 */
@Component
public class RmCaseDecisionHandler implements WorkflowDecisionHandler {

    private static final Logger log = LoggerFactory.getLogger(RmCaseDecisionHandler.class);

    private final RmCaseService rmCases;

    public RmCaseDecisionHandler(RmCaseService rmCases) {
        this.rmCases = rmCases;
    }

    @Override
    public String subjectType() {
        return WorkflowConstants.SUBJECT_RM_CASE;
    }

    @Override
    public void apply(WorkflowDecision decision) {
        if (!WorkflowConstants.DECISION_ALLOCATED.equals(decision.decision())) {
            log.info("workflow.rm-case.closed instance={} profile={} outcome={}", decision.instanceId(), decision.subjectId(), decision.decision());
            return;
        }
        Object manager = decision.variables().get(WorkflowConstants.VAR_ALLOCATED_TO);
        if (decision.subjectId() == null || !(manager instanceof String managerId) || managerId.isBlank()) {
            log.warn("workflow.rm-case.allocation-incomplete instance={}", decision.instanceId());
            return;
        }
        rmCases.recordWorkflowAssignment(decision.subjectId(), managerId);
    }
}
