package com.rider.onboardingservice.integration.workflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.onboardingservice.integration.OutboundCallProfiles;
import com.rider.onboardingservice.integration.workflow.dto.CompleteTaskRequest;
import com.rider.onboardingservice.integration.workflow.dto.StartInstanceRequest;
import com.rider.onboardingservice.integration.workflow.dto.WorkflowInstanceStatus;
import com.rider.onboardingservice.integration.workflow.dto.WorkflowTask;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.List;
import java.util.Map;

/**
 * HTTP client for the sibling Rider_WorkflowService (generic Flowable-backed review/approval
 * engine, built in parallel — its own code is intentionally never read; this client is
 * written strictly against the contract given to this service):
 *
 *   POST   {url}/workflow/processes/{processKey}/instances  -> { "instanceId": string }
 *   GET    {url}/workflow/tasks?processKey=&subjectType=    -> [ { taskId, processInstanceId, processKey, createdAt, variables } ]
 *   POST   {url}/workflow/tasks/{taskId}/complete            body: { variables: { decision, reason? } }
 *   GET    {url}/workflow/instances/{instanceId}             -> { instanceId, active, variables }
 *
 * We don't know for certain WorkflowService wraps responses in the exact same
 * {status,data,message} envelope this service uses, so every response is parsed
 * defensively as a generic tree: if a top-level "data" field is present it's unwrapped,
 * otherwise the raw body is used as-is. A WARN is logged (never an opaque NPE) whenever the
 * shape doesn't match what's expected.
 *
 * Modeled structurally on Rider_DispatchService's DmsServiceClient (WebClient injection by
 * @Qualifier, ParameterizedTypeReference response deserialization, WebClientResponseException
 * summarization). Unlike that service's best-effort clients, EVERY failure here — including
 * an unreachable/unexpected-shape response for startReview/completeTask — is surfaced as a
 * {@link WorkflowIntegrationException}; this is a hard requirement per the plan (a failed
 * review-start or task-complete must never be a silently-dropped side effect).
 */
@Component
@Slf4j
public class WorkflowServiceClient {

    private final WebClient webClient;
    private final ObjectMapper objectMapper;
    /** Review start, task completion and return change state without a key: never repeated. Reads are retried. */
    private final ResilientCaller caller = OutboundCallProfiles.workflow();

    public WorkflowServiceClient(@Qualifier("workflowWebClient") WebClient webClient, ObjectMapper objectMapper) {
        this.webClient = webClient;
        this.objectMapper = objectMapper;
    }

    public String startReview(String subjectType, String subjectId, String processKey,
                               String callbackUrl, Map<String, Object> variables) {
        StartInstanceRequest body = new StartInstanceRequest(subjectType, subjectId, callbackUrl, variables);
        try {
            JsonNode raw = caller.callBlocking(() -> webClient.post()
                    .uri("/workflow/processes/{processKey}/instances", processKey)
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
        } catch (WorkflowIntegrationException e) {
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
        return listTasks(processKey, subjectType, null);
    }

    /**
     * Open tasks. With {@code reviewerToken} the call is made as that reviewer and only the tasks they may act on
     * come back (assigned or offered to them, or open to everyone); without it, every task.
     */
    public List<WorkflowTask> listTasks(String processKey, String subjectType, String reviewerToken) {
        try {
            WebClient client = StringUtils.hasText(reviewerToken)
                    ? webClient.mutate().defaultHeaders(h -> h.setBearerAuth(reviewerToken)).build()
                    : webClient;
            JsonNode raw = caller.callBlocking(() -> client.get()
                    .uri(uriBuilder -> {
                        var b = uriBuilder.path("/workflow/tasks");
                        if (StringUtils.hasText(reviewerToken)) {
                            b = b.queryParam("view", "ACTIONABLE");
                        }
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
        } catch (WebClientResponseException e) {
            log.error("Rider_WorkflowService listTasks failed: {} {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new WorkflowIntegrationException("Unable to list review tasks: " + summarize(e));
        } catch (Exception e) {
            log.error("Rider_WorkflowService listTasks call failed: {}", e.getMessage());
            throw new WorkflowIntegrationException("Unable to reach Rider_WorkflowService to list review tasks.", e);
        }
    }

    /**
     * Completes a review task. When {@code reviewerToken} (the signed-in admin's own bearer token) is given the
     * call is made AS that person, so Rider_WorkflowService applies its assignment rules (assignee / offered-to
     * roles) to them and records them as the decider. Without it the call uses this service's identity and only
     * names the reviewer in {@code actorId}, which skips those rules.
     */
    public void completeTask(String taskId, String decision, String reason, String actorId, String reviewerToken) {
        Map<String, Object> variables = StringUtils.hasText(reason)
                ? Map.of("decision", decision, "reason", reason)
                : Map.of("decision", decision);
        CompleteTaskRequest body = new CompleteTaskRequest(variables, StringUtils.hasText(actorId) ? actorId : null,
                StringUtils.hasText(reason) ? reason : null);
        try {
            WebClient client = StringUtils.hasText(reviewerToken)
                    ? webClient.mutate().defaultHeaders(h -> h.setBearerAuth(reviewerToken)).build()
                    : webClient;
            caller.callBlocking(() -> client.post()
                    .uri("/workflow/tasks/{taskId}/complete", taskId)
                    .bodyValue(body)
                    .retrieve()
                    .toBodilessEntity(), Idempotency.UNSAFE);
        } catch (WebClientResponseException e) {
            log.error("Rider_WorkflowService completeTask rejected for taskId={}: {} {}",
                    taskId, e.getStatusCode(), e.getResponseBodyAsString());
            throw new WorkflowIntegrationException("Unable to complete review task: " + summarize(e));
        } catch (Exception e) {
            log.error("Rider_WorkflowService completeTask call failed for taskId={}: {}", taskId, e.getMessage());
            throw new WorkflowIntegrationException("Unable to reach Rider_WorkflowService to complete the review task.", e);
        }
    }

    /**
     * Sends a running review back to the applicant: Workflow records who returned it and why, and ends the instance.
     * With {@code reviewerToken} the call is made as the reviewer (so Workflow checks they may act on the step).
     */
    public void returnInstance(String instanceId, String reason, String actorId, String reviewerToken) {
        try {
            WebClient client = StringUtils.hasText(reviewerToken)
                    ? webClient.mutate().defaultHeaders(h -> h.setBearerAuth(reviewerToken)).build()
                    : webClient;
            caller.callBlocking(() -> client.post()
                    .uri("/workflow/instances/{instanceId}/return", instanceId)
                    .bodyValue(java.util.Map.of("reason", reason, "actorId", StringUtils.hasText(actorId) ? actorId : ""))
                    .retrieve()
                    .toBodilessEntity(), Idempotency.UNSAFE);
        } catch (WebClientResponseException e) {
            log.error("Rider_WorkflowService returnInstance rejected for instanceId={}: {} {}",
                    instanceId, e.getStatusCode(), e.getResponseBodyAsString());
            throw new WorkflowIntegrationException("Unable to return the review: " + summarize(e));
        } catch (Exception e) {
            log.error("Rider_WorkflowService returnInstance call failed for instanceId={}: {}", instanceId, e.getMessage());
            throw new WorkflowIntegrationException("Unable to reach Rider_WorkflowService to return the review.", e);
        }
    }

    public WorkflowInstanceStatus getInstance(String instanceId) {
        try {
            JsonNode raw = caller.callBlocking(() -> webClient.get()
                    .uri("/workflow/instances/{instanceId}", instanceId)
                    .retrieve()
                    .bodyToMono(JsonNode.class), Idempotency.SAFE);
            JsonNode payload = unwrap(raw);
            if (payload == null) {
                log.warn("Rider_WorkflowService getInstance response was empty for instanceId={}", instanceId);
                return null;
            }
            return objectMapper.convertValue(payload, WorkflowInstanceStatus.class);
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
     * Whether Rider_WorkflowService can start a review with this process key for the organization: a deployed, not
     * suspended definition that is shared or owned by that organization. Read-only (GET, so the resilient caller may
     * repeat it); the organization is the {@code tenantId} parameter and the correlation id is forwarded by the client.
     *
     * @throws WorkflowIntegrationException when the workflow service cannot answer (outage, timeout, error status, or
     *                                      an answer without {@code exists}); never reported as "does not exist"
     */
    public boolean processExists(String processKey, String tenantId) {
        try {
            JsonNode raw = caller.callBlocking(() -> webClient.get()
                    .uri(uriBuilder -> uriBuilder.path(WorkflowClientConstants.PROCESS_EXISTS_PATH)
                            .queryParam("processKey", processKey)
                            .queryParam("tenantId", tenantId)
                            .build())
                    .retrieve()
                    .bodyToMono(JsonNode.class), Idempotency.SAFE);
            JsonNode payload = unwrap(raw);
            if (payload == null || !payload.hasNonNull("exists") || !payload.get("exists").isBoolean()) {
                log.warn("Rider_WorkflowService processExists response missing 'exists' for processKey={}: {}", processKey, raw);
                throw new WorkflowIntegrationException("Rider_WorkflowService did not say whether process " + processKey + " exists.");
            }
            return payload.get("exists").asBoolean();
        } catch (WorkflowIntegrationException e) {
            throw e;
        } catch (WebClientResponseException e) {
            log.error("Rider_WorkflowService processExists rejected for processKey={}: {}", processKey, e.getStatusCode());
            throw new WorkflowIntegrationException("Unable to check the review process: " + summarize(e), e);
        } catch (Exception e) {
            log.error("Rider_WorkflowService processExists call failed for processKey={}: {}", processKey, e.getMessage());
            throw new WorkflowIntegrationException("Unable to reach Rider_WorkflowService to check the review process.", e);
        }
    }

    /**
     * Unwraps Rider_WorkflowService's actual response envelope. WorkflowService ported
     * Rider_PricingService's {@code ResponseObject} shape ({@code {status, object, errorMsg}})
     * rather than this service's own {@code {status, data, message}} shape -- the two services
     * were built in parallel against separate templates, so this checks for "object" (the
     * real field) first, falling back to "data" defensively in case that ever changes, and
     * finally the raw node as-is if neither wrapper field is present.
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

    /** The workflow service's own message (its envelope's errorMsg) when there is one, else the raw body. */
    private String summarize(WebClientResponseException e) {
        String body = e.getResponseBodyAsString();
        if (!StringUtils.hasText(body)) {
            return e.getStatusText();
        }
        try {
            String message = objectMapper.readTree(body).path("errorMsg").asText("");
            return StringUtils.hasText(message) ? message : body;
        } catch (Exception ignored) {
            return body;
        }
    }

    /** Named holder purely so convertValue has a concrete generic List<WorkflowTask> target. */
    private static class ParameterizedTypeReferenceHolder
            extends com.fasterxml.jackson.core.type.TypeReference<List<WorkflowTask>> {
    }
}
