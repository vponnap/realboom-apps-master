package com.rider.onboardingservice.readiness.adapter.out;

import com.rider.onboardingservice.integration.workflow.WorkflowIntegrationException;
import com.rider.onboardingservice.integration.workflow.WorkflowServiceClient;
import com.rider.onboardingservice.readiness.application.ReviewProcessLookup;
import com.rider.onboardingservice.readiness.application.ReviewProcessLookupException;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeoutException;

/** Outbound adapter: answers the review-process lookup through {@link WorkflowServiceClient}. */
@Component
public class WorkflowReviewProcessLookup implements ReviewProcessLookup {

    private static final String TIMEOUT_EXCEPTION_SUFFIX = "TimeoutException";

    private final WorkflowServiceClient client;

    public WorkflowReviewProcessLookup(WorkflowServiceClient client) {
        this.client = client;
    }

    @Override
    public boolean exists(String processKey, String tenantId) {
        try {
            return client.processExists(processKey, tenantId);
        } catch (WorkflowIntegrationException e) {
            throw new ReviewProcessLookupException(e.getMessage(), isTimeout(e), e);
        }
    }

    private static boolean isTimeout(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause() == c ? null : c.getCause()) {
            if (c instanceof TimeoutException || c.getClass().getName().endsWith(TIMEOUT_EXCEPTION_SUFFIX)) {
                return true;
            }
        }
        return false;
    }
}
