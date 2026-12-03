package com.matrimonial.api.service.workflow;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.matrimonial.api.config.WorkflowProperties;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.HashMap;
import java.util.Map;

/**
 * Starts workflow instances through the resilient client. Starting is not idempotent on the engine side, so it is not
 * retried: a failure surfaces as {@code DownstreamUnavailableException} and the caller decides (keep the item waiting
 * and try again later), instead of risking two tickets for one profile.
 */
@Component
public class WebClientWorkflowClient implements WorkflowClient {

    record StartRequest(String subjectType, String subjectId, String callbackUrl, Map<String, Object> variables) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Started(String instanceId) {
    }

    /** The workflow service's response envelope; only the instance id is needed. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Envelope(Started object) {
    }

    private final WebClient webClient;
    private final ResilientCaller caller;
    private final WorkflowProperties properties;

    public WebClientWorkflowClient(@Qualifier("workflowWebClient") WebClient webClient,
                                   @Qualifier("workflowResilientCaller") ResilientCaller caller,
                                   WorkflowProperties properties) {
        this.webClient = webClient;
        this.caller = caller;
        this.properties = properties;
    }

    @Override
    public String start(String processKey, String subjectType, String subjectId, Map<String, Object> variables) {
        StartRequest body = new StartRequest(subjectType, subjectId,
                properties.getCallbackBaseUrl() + WorkflowConstants.CALLBACK_PATH,
                variables == null ? Map.of() : new HashMap<>(variables));
        Envelope envelope = caller.callBlocking(() -> webClient.post()
                .uri(WorkflowConstants.START_PATH, processKey)
                .bodyValue(body)
                .retrieve()
                .bodyToMono(Envelope.class), Idempotency.UNSAFE);
        if (envelope == null || envelope.object() == null || envelope.object().instanceId() == null) {
            throw new IllegalStateException("Workflow service did not return an instance id for " + processKey);
        }
        return envelope.object().instanceId();
    }
}
