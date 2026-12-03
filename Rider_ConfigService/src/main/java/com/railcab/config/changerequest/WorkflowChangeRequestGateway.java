package com.railcab.config.changerequest;

import com.railcab.config.security.TenantConstants;
import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import reactor.core.publisher.Mono;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.config.common.ConfigException;
import com.railcab.config.config.ConfigServiceProperties;

import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;

/**
 * Calls {@code POST /api/v1/workflow/change-requests} on Rider_WorkflowService with the caller's own bearer token
 * (so the admin is the maker). The service is found through Eureka by name unless
 * {@code railcab.config.workflow.base-url} is set. The call runs through a {@link ResilientCaller} (timeout,
 * bulkhead, circuit breaker) as {@link Idempotency#UNSAFE}: a submit creates a change request, so it is never
 * retried (a timeout may already have created it). Every failure to submit ends as a 503, so a HIGH change is
 * never applied silently. A 4xx answer from Workflow is a rejection of the request itself and is not counted
 * against the breaker.
 */
@Component
public class WorkflowChangeRequestGateway implements ChangeRequestGateway {
    private static final Logger log = LoggerFactory.getLogger(WorkflowChangeRequestGateway.class);

    private final WebClient client;
    private final ObjectMapper objectMapper;
    private final ResilientCaller caller;

    public WorkflowChangeRequestGateway(@org.springframework.cloud.client.loadbalancer.LoadBalanced WebClient.Builder loadBalanced,
                                        ConfigServiceProperties properties, ObjectMapper objectMapper,
                                        @org.springframework.beans.factory.annotation.Qualifier("workflowResilientCaller") ResilientCaller caller) {
        ConfigServiceProperties.Workflow cfg = properties.getWorkflow();
        boolean explicit = cfg.getBaseUrl() != null && !cfg.getBaseUrl().isBlank();
        String base = (explicit ? cfg.getBaseUrl() : cfg.getDiscoveryUrl()).trim().replaceAll("/+$", "");
        this.client = (explicit ? WebClient.builder() : loadBalanced.clone()).baseUrl(base)
                .filter(CorrelationIdPropagation.filter())
                .filter(com.railcab.resilient.TenantIdPropagation.filter()).build();
        this.objectMapper = objectMapper;
        this.caller = caller;
    }

    @Override
    public SubmittedChangeRequest submit(Submission s, String bearerToken) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("subjectType", s.subjectType());
        body.put("subjectId", s.subjectId());
        body.put("title", s.title());
        if (s.summary() != null) {
            body.put("summary", s.summary());
        }
        body.put("before", s.before());
        body.put("after", s.after());
        body.put("callbackUrl", s.callbackUrl());
        if (s.comment() != null) {
            body.put("comment", s.comment());
        }
        try {
            Answer answer = post(body, bearerToken);
            if (answer.status() >= 400) {
                // The request itself was refused (bad token, not allowed, invalid): not a service failure.
                log.warn("config.workflow.submit-rejected status={}", answer.status());
                HttpStatus passThrough = answer.status() == 401 || answer.status() == 403
                        ? HttpStatus.valueOf(answer.status()) : HttpStatus.BAD_REQUEST;
                throw new ConfigException("The approval service rejected the change request (HTTP " + answer.status() + ")",
                        passThrough);
            }
            return parse(answer.body());
        } catch (ConfigException e) {
            throw e;
        } catch (DownstreamUnavailableException e) {
            log.warn("config.workflow.unavailable reason={}", e.reason());
            if (e.reason() == DownstreamUnavailableException.Reason.CIRCUIT_OPEN) {
                throw ConfigException.unavailable("The approval service is temporarily unavailable. Nothing was changed.");
            }
            throw ConfigException.unavailable(ChangeRequestConstants.WORKFLOW_UNAVAILABLE_MESSAGE);
        } catch (RuntimeException e) {
            log.warn("config.workflow.submit-failed reason={}", e.getClass().getSimpleName());
            throw ConfigException.unavailable(ChangeRequestConstants.WORKFLOW_UNAVAILABLE_MESSAGE);
        }
    }

    /** HTTP status and body of Workflow's answer (below 500); 5xx, timeouts and connection errors throw. */
    private record Answer(int status, String body) {
    }

    private Answer post(Map<String, Object> body, String bearerToken) {
        WebClient.RequestBodySpec request = client.post().uri(ChangeRequestConstants.SUBMIT_PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, TenantConstants.BEARER_PREFIX + bearerToken);
        String correlationId = MDC.get(CorrelationIdPropagation.MDC_KEY);
        if (correlationId != null) {
            request = request.header(CorrelationIdPropagation.HEADER, correlationId);
        }
        WebClient.RequestBodySpec spec = request;
        Answer answer = caller.callBlocking(() -> spec.bodyValue(body)
                .exchangeToMono(response -> response.bodyToMono(String.class).defaultIfEmpty("")
                        .flatMap(text -> response.statusCode().is5xxServerError()
                                // 5xx counts against the breaker; surfaced as an error so the caller classifies it.
                                ? Mono.<Answer>error(WebClientResponseException.create(response.statusCode().value(),
                                        "Approval service answered HTTP " + response.statusCode().value(),
                                        response.headers().asHttpHeaders(), text.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                                        java.nio.charset.StandardCharsets.UTF_8))
                                : Mono.just(new Answer(response.statusCode().value(), text)))),
                Idempotency.UNSAFE);
        if (answer == null) {
            throw new IllegalStateException("No answer from the approval service");
        }
        return answer;
    }

    private SubmittedChangeRequest parse(String response) {
        try {
            JsonNode root = objectMapper.readTree(response);
            JsonNode object = root.path("object");
            JsonNode request = object.has("request") ? object.get("request") : object;
            String id = request.path("id").asText(null);
            if (id == null || id.isBlank()) {
                throw ConfigException.unavailable("The approval service returned no request id. Nothing was changed.");
            }
            return new SubmittedChangeRequest(id, request.path("status").asText("PENDING"));
        } catch (com.fasterxml.jackson.core.JsonProcessingException | NullPointerException e) {
            throw ConfigException.unavailable("The approval service answer could not be read. Nothing was changed.");
        }
    }
}
