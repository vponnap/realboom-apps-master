package com.matrimonial.api.service.workflow;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Hands an incoming decision to the handler for its subject type. */
@Service
public class WorkflowDecisionDispatcher {

    private static final Logger log = LoggerFactory.getLogger(WorkflowDecisionDispatcher.class);

    private final Map<String, WorkflowDecisionHandler> handlers = new HashMap<>();

    public WorkflowDecisionDispatcher(List<WorkflowDecisionHandler> all) {
        for (WorkflowDecisionHandler handler : all) {
            if (handlers.put(handler.subjectType(), handler) != null) {
                throw new IllegalStateException("Two workflow handlers for subject type " + handler.subjectType());
            }
        }
    }

    /**
     * @return true when a handler applied it; false when no handler owns the subject type (the caller answers 422, so
     *         the workflow service keeps the callback visible as undelivered instead of losing the decision)
     */
    public boolean dispatch(WorkflowDecision decision) {
        WorkflowDecisionHandler handler = decision.subjectType() == null ? null : handlers.get(decision.subjectType());
        if (handler == null) {
            log.warn("workflow.decision.unhandled instance={} subjectType={}", decision.instanceId(), decision.subjectType());
            return false;
        }
        handler.apply(decision);
        return true;
    }
}
