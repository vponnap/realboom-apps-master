package com.matrimonial.api.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Where Rider_WorkflowService is and how it reaches this API back. */
@Data
@ConfigurationProperties(prefix = "app.workflow")
public class WorkflowProperties {

    /** Whether review flows hand their tickets to the workflow service. */
    private boolean enabled = false;

    /** Base URL of the workflow service, without the {@code /api/v1/workflow} prefix. */
    private String baseUrl = "http://localhost:9119";

    /** Base URL the workflow service uses to call this API with the end-of-flow decision. */
    private String callbackBaseUrl = "http://localhost:9004";

    /** Per-call timeout in milliseconds. */
    private long timeoutMs = 5000;
}
