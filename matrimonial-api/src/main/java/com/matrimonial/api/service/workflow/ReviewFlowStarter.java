package com.matrimonial.api.service.workflow;

import com.matrimonial.api.config.WorkflowProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;

/**
 * Opens a review ticket in the workflow service for one subject, never failing the caller: if the flow is switched off
 * or the workflow service is unreachable the item simply stays in its existing ops queue.
 */
public class ReviewFlowStarter {

    private static final Logger log = LoggerFactory.getLogger(ReviewFlowStarter.class);

    private final WorkflowProperties properties;
    private final WorkflowClient workflow;

    public ReviewFlowStarter(WorkflowProperties properties, WorkflowClient workflow) {
        this.properties = properties;
        this.workflow = workflow;
    }

    /** @return true when a ticket was opened */
    public boolean start(String processKey, String subjectType, String subjectId) {
        if (!properties.isEnabled()) {
            return false;
        }
        try {
            String instanceId = workflow.start(processKey, subjectType, subjectId, Map.of());
            log.info("workflow.review.started process={} subject={} instance={}", processKey, subjectId, instanceId);
            return true;
        } catch (RuntimeException e) {
            log.warn("workflow.review.not-started process={} subject={} reason={}; it stays in its ops queue",
                    processKey, subjectId, e.getClass().getSimpleName());
            return false;
        }
    }
}
