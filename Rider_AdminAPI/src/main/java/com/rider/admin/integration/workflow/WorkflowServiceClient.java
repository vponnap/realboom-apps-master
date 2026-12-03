package com.rider.admin.integration.workflow;

import com.rider.admin.integration.IntegrationConstants;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.admin.integration.InternalApiErrors;
import com.rider.admin.integration.resilience.DownstreamDefaults;
import com.rider.admin.integration.resilience.ResilientCallers;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.integration.workflow.dto.CompleteTaskRequest;
import com.rider.admin.integration.workflow.dto.StartInstanceRequest;
import com.rider.admin.integration.workflow.dto.WorkflowInstanceStatus;
import com.rider.admin.integration.workflow.dto.WorkflowTask;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import reactor.core.publisher.Mono;

/**
 * HTTP client for the sibling Rider_WorkflowService (generic Flowable-backed review/approval
 * engine). This is a near-verbatim port of Rider_OnboardingService's already-proven
 * {@code com.rider.onboardingservice.integration.workflow.WorkflowServiceClient} — this is the
 * SECOND real consumer of Rider_WorkflowService (support-ticket resolution review), and the
 * integration pattern below (client shape, unwrap() logic, WebClient auth header) is copied
 * deliberately rather than reinvented, per that service's proven live-integration-tested design.
 *
 *   POST   {url}/workflow/processes/{processKey}/instances  -> { "instanceId": string }
 *   GET    {url}/workflow/tasks?processKey=&subjectType=    -> [ { taskId, processInstanceId, processKey, createdAt, variables } ]
 *   POST   {url}/workflow/tasks/{taskId}/complete            body: { variables: { decision, reason? } }
 *   GET    {url}/workflow/instances/{instanceId}             -> { instanceId, active, variables }
 *
 * Every failure here (including an unreachable/unexpected-shape response for
 * startReview/completeTask) is surfaced as a {@link WorkflowIntegrationException} — a failed
 * review-start or task-complete must never be a silently-dropped side effect.
 */
@Component
@Slf4j
public class WorkflowServiceClient {


    private final WebClient webClient;
    private final ObjectMapper objectMapper;
    private final ResilientCaller caller;

    public WorkflowServiceClient(@Qualifier("workflowWebClient") WebClient webClient, ObjectMapper objectMapper,
                                 ResilientCallers callers) {
        this.webClient = webClient;
        this.objectMapper = objectMapper;
        this.caller = callers.get(DownstreamDefaults.WORKFLOW);
    }

    /**
     * Runs one call through the shared {@link ResilientCaller} (timeout, circuit breaker, bulkhead; retries only
     * when {@code idempotency} is SAFE). When Workflow gives no answer (timeout, retries exhausted, breaker open,
     * overloaded) the result is a 503 {@link riderException}, which callers let propagate; a response Workflow did
     * give (a rejection) still surfaces as the {@link WebClientResponseException} the methods below translate.
     */
    private <T> T send(Supplier<Mono<T>> request, Idempotency idempotency) {
        try {
            return caller.callBlocking(request, idempotency);
        } catch (DownstreamUnavailableException e) {
            throw InternalApiErrors.unavailable(IntegrationConstants.WORKFLOW_SERVICE, e);
        }
    }

    public String startReview(String subjectType, String subjectId, String processKey,
                               String callbackUrl, Map<String, Object> variables) {
        StartInstanceRequest body = new StartInstanceRequest(subjectType, subjectId, callbackUrl, variables);
        try {
            // POST that creates an instance and carries no idempotency key: never retried.
            JsonNode raw = send(() -> webClient.post()
                    .uri(IntegrationConstants.WORKFLOW_PROCESS_INSTANCES_PATH, processKey)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(JsonNode.class), Idempotency.UNSAFE);
            JsonNode payload = unwrap(raw);
            if (payload == null || !payload.hasNonNull("instanceId")) {
                log.warn("Rider_WorkflowService startReview response missing 'instanceId' for subjectId={}: {}",
                        subjectId, raw);
                throw new WorkflowIntegrationException(
                        "Rider_WorkflowService did not return an instanceId when starting review for subjectId=" + subjectId);
            }
            return payload.get("instanceId").asText();
        } catch (WorkflowIntegrationException | riderException e) {
            throw e;
        } catch (WebClientResponseException e) {
            log.error("Rider_WorkflowService startReview rejected for subjectId={}: {} {}",
                    subjectId, e.getStatusCode(), e.getResponseBodyAsString());
            throw new WorkflowIntegrationException("Unable to start review: " + summarize(e));
        } catch (Exception e) {
            log.error("Rider_WorkflowService startReview call failed for subjectId={}: {}", subjectId, e.getMessage());
            throw new WorkflowIntegrationException("Unable to reach Rider_WorkflowService to start review.", e);
        }
    }

    public List<WorkflowTask> listTasks(String processKey, String subjectType) {
        try {
            JsonNode raw = send(() -> webClient.get()
                    .uri(uriBuilder -> {
                        var b = uriBuilder.path(IntegrationConstants.WORKFLOW_TASKS_PATH);
                        if (StringUtils.hasText(processKey)) {
                            b = b.queryParam("processKey", processKey);
                        }
                        if (StringUtils.hasText(subjectType)) {
                            b = b.queryParam("subjectType", subjectType);
                        }
                        return b.build();
                    })
                    .retrieve()
                    .bodyToMono(JsonNode.class), Idempotency.SAFE);
            JsonNode payload = unwrap(raw);
            if (payload == null || !payload.isArray()) {
                log.warn("Rider_WorkflowService listTasks response was not a list as expected: {}", raw);
                return List.of();
            }
            return objectMapper.convertValue(payload, new ParameterizedTypeReferenceHolder());
        } catch (riderException e) {
            throw e;
        } catch (WebClientResponseException e) {
            log.error("Rider_WorkflowService listTasks failed: {} {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new WorkflowIntegrationException("Unable to list review tasks: " + summarize(e));
        } catch (Exception e) {
            log.error("Rider_WorkflowService listTasks call failed: {}", e.getMessage());
            throw new WorkflowIntegrationException("Unable to reach Rider_WorkflowService to list review tasks.", e);
        }
    }

    public void completeTask(String taskId, String decision, String reason) {
        Map<String, Object> variables = StringUtils.hasText(reason)
                ? Map.of("decision", decision, "reason", reason)
                : Map.of("decision", decision);
        CompleteTaskRequest body = new CompleteTaskRequest(variables);
        try {
            // Completing a task is not idempotent (a second attempt is rejected, or worse, completes the next step).
            send(() -> webClient.post()
                    .uri(IntegrationConstants.WORKFLOW_TASK_COMPLETE_PATH, taskId)
                    .bodyValue(body)
                    .retrieve()
                    .toBodilessEntity(), Idempotency.UNSAFE);
        } catch (riderException e) {
            throw e;
        } catch (WebClientResponseException e) {
            log.error("Rider_WorkflowService completeTask rejected for taskId={}: {} {}",
                    taskId, e.getStatusCode(), e.getResponseBodyAsString());
            throw new WorkflowIntegrationException("Unable to complete review task: " + summarize(e));
        } catch (Exception e) {
            log.error("Rider_WorkflowService completeTask call failed for taskId={}: {}", taskId, e.getMessage());
            throw new WorkflowIntegrationException("Unable to reach Rider_WorkflowService to complete the review task.", e);
        }
    }

    public WorkflowInstanceStatus getInstance(String instanceId) {
        try {
            JsonNode raw = send(() -> webClient.get()
                    .uri(IntegrationConstants.WORKFLOW_INSTANCE_PATH, instanceId)
                    .retrieve()
                    .bodyToMono(JsonNode.class), Idempotency.SAFE);
            JsonNode payload = unwrap(raw);
            if (payload == null) {
                log.warn("Rider_WorkflowService getInstance response was empty for instanceId={}", instanceId);
                return null;
            }
            return objectMapper.convertValue(payload, WorkflowInstanceStatus.class);
        } catch (riderException e) {
            throw e;
        } catch (WebClientResponseException e) {
            log.error("Rider_WorkflowService getInstance failed for instanceId={}: {} {}",
                    instanceId, e.getStatusCode(), e.getResponseBodyAsString());
            throw new WorkflowIntegrationException("Unable to fetch workflow instance status: " + summarize(e));
        } catch (Exception e) {
            log.error("Rider_WorkflowService getInstance call failed for instanceId={}: {}", instanceId, e.getMessage());
            throw new WorkflowIntegrationException("Unable to reach Rider_WorkflowService to fetch instance status.", e);
        }
    }

    /**
     * Unwraps Rider_WorkflowService's actual response envelope: {@code {status, object, errorMsg}}
     * (ported from Rider_PricingService), NOT this platform's more common {@code {status, data,
     * message}} shape. Checks "object" first (the real field), falling back to "data"
     * defensively, and finally the raw node as-is if neither wrapper field is present. Copied
     * verbatim from Rider_OnboardingService's already-proven unwrap() — do not guess a different
     * field name here.
     */
    private JsonNode unwrap(JsonNode raw) {
        if (raw == null || raw.isNull()) {
            return null;
        }
        if (raw.isObject() && raw.has("object")) {
            return raw.get("object");
        }
        if (raw.isObject() && raw.has("data")) {
            return raw.get("data");
        }
        return raw;
    }

    private String summarize(WebClientResponseException e) {
        String body = e.getResponseBodyAsString();
        return StringUtils.hasText(body) ? body : e.getStatusText();
    }

    /** Named holder purely so convertValue has a concrete generic List<WorkflowTask> target. */
    private static class ParameterizedTypeReferenceHolder
            extends com.fasterxml.jackson.core.type.TypeReference<List<WorkflowTask>> {
    }
}
