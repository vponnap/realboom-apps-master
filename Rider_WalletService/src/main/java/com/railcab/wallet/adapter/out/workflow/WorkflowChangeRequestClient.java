package com.railcab.wallet.adapter.out.workflow;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.port.ApprovalWorkflow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static com.railcab.wallet.adapter.out.workflow.WorkflowClientConstants.*;

/**
 * Sends a request for approval to Rider_WorkflowService ({@code POST /api/v1/workflow/change-requests}) with the caller's own
 * bearer token, so the administrator is the maker. A submit creates a request, so it is never retried; any failure to submit
 * ends as a refusal and nothing is posted.
 */
@Component
public class WorkflowChangeRequestClient implements ApprovalWorkflow {
    private static final Logger log = LoggerFactory.getLogger(WorkflowChangeRequestClient.class);

    private final WebClient client;
    private final ObjectMapper json;
    private final ResilientCaller caller;

    public WorkflowChangeRequestClient(ObjectMapper json, @Qualifier("workflowResilientCaller") ResilientCaller caller,
                                       @Value("${railcab.wallet.workflow.base-url:http://localhost:9119}") String baseUrl) {
        this.client = WebClient.builder().baseUrl(baseUrl.trim().replaceAll(TRAILING_SLASHES, "")).build();
        this.json = json;
        this.caller = caller;
    }

    @Override
    public Submitted submit(Submission s, String bearerToken) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put(FIELD_SUBJECT_TYPE, s.subjectType());
        body.put(FIELD_SUBJECT_ID, s.subjectId());
        body.put(FIELD_TITLE, s.title());
        body.put(FIELD_SUMMARY, s.summary());
        body.put(FIELD_BEFORE, s.before());
        body.put(FIELD_AFTER, s.after());
        body.put(FIELD_CALLBACK_URL, s.callbackUrl());
        body.put(FIELD_FLOW_KEY, s.flowKey());
        try {
            Answer answer = post(body, bearerToken);
            if (answer.status() >= 400) {
                log.warn("wallet.workflow.submit-rejected status={}", answer.status());
                throw new WalletDomainException(answer.status() == 401 || answer.status() == 403
                        ? WalletErrorCode.FORBIDDEN : WalletErrorCode.VALIDATION_ERROR,
                        "The approval service refused the request (HTTP " + answer.status() + ")");
            }
            return parse(answer.body());
        } catch (WalletDomainException e) {
            throw e;
        } catch (DownstreamUnavailableException e) {
            log.warn("wallet.workflow.unavailable reason={}", e.reason());
            throw new WalletDomainException(WalletErrorCode.DOWNSTREAM_UNAVAILABLE, "The approval service is unavailable. Nothing was sent.");
        } catch (RuntimeException e) {
            log.warn("wallet.workflow.submit-failed reason={}", e.getClass().getSimpleName());
            throw new WalletDomainException(WalletErrorCode.DOWNSTREAM_UNAVAILABLE, "The approval service is unavailable. Nothing was sent.");
        }
    }

    private record Answer(int status, String body) {
    }

    private Answer post(Map<String, Object> body, String bearerToken) {
        WebClient.RequestBodySpec request = client.post().uri(SUBMIT_PATH).contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, BEARER_PREFIX + bearerToken);
        Answer answer = caller.callBlocking(() -> request.bodyValue(body)
                .exchangeToMono(response -> response.bodyToMono(String.class).defaultIfEmpty("")
                        .flatMap(text -> response.statusCode().is5xxServerError()
                                ? Mono.<Answer>error(WebClientResponseException.create(response.statusCode().value(),
                                        "Approval service answered HTTP " + response.statusCode().value(),
                                        response.headers().asHttpHeaders(), text.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8))
                                : Mono.just(new Answer(response.statusCode().value(), text)))),
                Idempotency.UNSAFE);
        if (answer == null) {
            throw new IllegalStateException("No answer from the approval service");
        }
        return answer;
    }

    private Submitted parse(String response) {
        try {
            JsonNode object = json.readTree(response).path(RESPONSE_OBJECT);
            JsonNode request = object.has(RESPONSE_REQUEST) ? object.get(RESPONSE_REQUEST) : object;
            String id = request.path(RESPONSE_ID).asText(null);
            if (id == null || id.isBlank()) {
                throw new WalletDomainException(WalletErrorCode.DOWNSTREAM_UNAVAILABLE, "The approval service returned no request id. Nothing was sent.");
            }
            return new Submitted(id, request.path(RESPONSE_STATUS).asText(DEFAULT_STATUS));
        } catch (JsonProcessingException e) {
            throw new WalletDomainException(WalletErrorCode.DOWNSTREAM_UNAVAILABLE, "The approval service answer could not be read. Nothing was sent.");
        }
    }
}
