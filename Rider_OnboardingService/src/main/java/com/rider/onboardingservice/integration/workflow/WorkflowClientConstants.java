package com.rider.onboardingservice.integration.workflow;

/** Wire values of the calls to Rider_WorkflowService that are not inlined in the client. */
public final class WorkflowClientConstants {

    /** Internal (service token only) process lookup, relative to the client's base URL ({@code .../api/v1}). */
    public static final String PROCESS_EXISTS_PATH = "/workflow/internal/process-definitions/exists";

    private WorkflowClientConstants() {
    }
}
