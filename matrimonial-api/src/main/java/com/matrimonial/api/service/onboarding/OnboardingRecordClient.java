package com.matrimonial.api.service.onboarding;

import com.matrimonial.api.config.InternalServiceProperties;
import com.matrimonial.api.config.OnboardingServiceProperties;
import com.matrimonial.api.dto.CreateProfileRequest;
import com.matrimonial.api.service.workflow.ServiceTokens;
import com.matrimonial.api.util.ServiceCallConstants;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Records the signup of a customer an agent added (already created here and in Rider_UAM) in Rider_OnboardingService
 * ({@code POST /api/v1/internal/submissions/record}), so the answers are kept there with every other onboarding as an
 * approved {@code MATRIMONY_AGENT_MEMBER} submission. Best effort and fire-and-forget: the call is made in the background,
 * never delays or fails the agent's request, and a failure is only logged (user id and reason, never email or phone).
 * The onboarding side updates the submission it already has for the same account and organization, so a repeat is safe
 * and the call is retried on transient failures. Carries the service JWT (role SERVICE), the correlation id and the
 * organization the agent acts for.
 */
@Component
public class OnboardingRecordClient {

    private static final Logger log = LoggerFactory.getLogger(OnboardingRecordClient.class);

    private final WebClient webClient;
    private final ResilientCaller caller;
    private final boolean enabled;
    private final boolean hasServiceSecret;

    @Autowired
    public OnboardingRecordClient(OnboardingServiceProperties properties, InternalServiceProperties internal) {
        this(WebClient.builder()
                        .baseUrl(properties.getBaseUrl())
                        .clientConnector(new ReactorClientHttpConnector(HttpClient.create().responseTimeout(timeout(properties))))
                        .filter(CorrelationIdPropagation.filter())
                        .filter(ServiceTokens.filter(internal.getWorkflowJwtSecret(), ServiceCallConstants.SERVICE_NAME))
                        .build(),
                new ResilientCaller(OnboardingRecordConstants.CALLER, ResilienceProfile.defaults()
                        .withCallTimeout(timeout(properties)).withMaxAttempts(OnboardingRecordConstants.MAX_ATTEMPTS)),
                properties.isRecordAgentSignups(),
                internal.getWorkflowJwtSecret() != null && !internal.getWorkflowJwtSecret().isBlank());
    }

    /** For tests: any WebClient (e.g. one with a stub exchange function) and caller. */
    OnboardingRecordClient(WebClient webClient, ResilientCaller caller, boolean enabled, boolean hasServiceSecret) {
        this.webClient = webClient;
        this.caller = caller;
        this.enabled = enabled;
        this.hasServiceSecret = hasServiceSecret;
    }

    private static Duration timeout(OnboardingServiceProperties properties) {
        return Duration.ofMillis(Math.max(properties.getTimeoutMs(), ServiceCallConstants.MIN_CALL_TIMEOUT_MS));
    }

    /**
     * Records, in the background, the signup of the customer {@code userId} an agent of {@code tenantId} (null = none)
     * just added. Returns at once and never throws.
     */
    public void recordAgentSignup(String userId, String tenantId, String email, String mobile, CreateProfileRequest profile) {
        try {
            Mono<Void> call = record(userId, tenantId, email, mobile, profile);
            call.subscribe(ignored -> { }, error -> logFailure(userId, error));
        } catch (RuntimeException e) {
            logFailure(userId, e);
        }
    }

    /** The record call (nothing happens until it is subscribed); empty when recording is off or cannot be authenticated. */
    Mono<Void> record(String userId, String tenantId, String email, String mobile, CreateProfileRequest profile) {
        if (!enabled) {
            return Mono.empty();
        }
        if (!hasServiceSecret) {
            log.warn("onboarding.record.skipped user={} reason=no service JWT secret (app.internal.workflow-jwt-secret)", userId);
            return Mono.empty();
        }
        Map<String, Object> body = body(userId, AgentSignupAnswers.of(email, mobile, profile));
        // Captured now: the call runs (and may retry) on another thread, where the request's MDC is gone.
        String correlationId = MDC.get(CorrelationIdPropagation.MDC_KEY);
        return caller.call(() -> webClient.post().uri(OnboardingRecordConstants.RECORD_PATH)
                .headers(headers -> {
                    if (correlationId != null && !correlationId.isBlank()) {
                        headers.set(CorrelationIdPropagation.HEADER, correlationId);
                    }
                    if (tenantId != null && !tenantId.isBlank()) {
                        headers.set(ServiceCallConstants.TENANT_HEADER, tenantId);
                    }
                })
                .bodyValue(body)
                .retrieve()
                .toBodilessEntity(), Idempotency.SAFE)
                .doOnSuccess(ignored -> log.info("onboarding.record.done user={}", userId))
                .then();
    }

    /** The request body: type, account id, answers and source. */
    static Map<String, Object> body(String userId, Map<String, Object> answers) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put(OnboardingRecordConstants.FIELD_TYPE_CODE, OnboardingRecordConstants.AGENT_MEMBER_TYPE);
        body.put(OnboardingRecordConstants.FIELD_SUBJECT_ID, userId);
        body.put(OnboardingRecordConstants.FIELD_ANSWERS, answers);
        body.put(OnboardingRecordConstants.FIELD_SOURCE, OnboardingRecordConstants.SOURCE_AGENT);
        return body;
    }

    /** One warning line without personal data: the user id and why (HTTP status, outage reason or exception type). */
    private static void logFailure(String userId, Throwable error) {
        log.warn("onboarding.record.failed user={} reason={}", userId, describe(error));
    }

    static String describe(Throwable error) {
        if (error instanceof WebClientResponseException http) {
            return "HTTP " + http.getStatusCode().value();
        }
        if (error instanceof DownstreamUnavailableException down) {
            return "unavailable " + down.reason();
        }
        return error.getClass().getSimpleName();
    }
}
