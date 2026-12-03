package com.rider.workflowservice.changerequest;

import com.rider.workflowservice.common.CommonConstants;
import com.rider.workflowservice.config.CorrelationIdFilter;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;

/**
 * Calls the owner with the same WebClient (and so the same internal service token, role SERVICE) as the end-of-flow
 * callback of the other bundled processes. HTTP 2xx means applied, 409 means stale, anything else (including a timeout
 * or a refused connection) is a failure to retry. Only the status code or the exception type is kept as the reason:
 * response bodies and exception messages can echo URLs or credentials.
 */
@Slf4j
@Component
public class WebClientChangeRequestApplyClient implements ChangeRequestApplyClient {

    private final WebClient webClient;
    private final Duration timeout;

    public WebClientChangeRequestApplyClient(@Qualifier("callbackWebClient") WebClient callbackWebClient,
                                             @Value("${workflow.change-requests.apply-timeout-seconds:10}") long timeoutSeconds) {
        this.webClient = callbackWebClient;
        this.timeout = Duration.ofSeconds(Math.max(timeoutSeconds, 1));
    }

    @Override
    public ApplyResult apply(String callbackUrl, ApplyPayload payload) {
        try {
            WebClient.RequestBodySpec request = webClient.post().uri(java.net.URI.create(callbackUrl))
                    .header(CommonConstants.IDEMPOTENCY_HEADER, payload.changeRequestId());
            String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
            if (correlationId != null) {
                request = request.header(CorrelationIdFilter.HEADER, correlationId);
            }
            Integer status = request.bodyValue(payload)
                    .exchangeToMono(response -> response.toBodilessEntity().map(entity -> response.statusCode().value()))
                    .block(timeout);
            if (status == null) {
                return ApplyResult.failed("No answer from the owner");
            }
            if (status >= 200 && status < 300) {
                return ApplyResult.applied();
            }
            if (status == 409) {
                return ApplyResult.stale();
            }
            return ApplyResult.failed("Owner answered HTTP " + status);
        } catch (RuntimeException e) {
            log.warn("workflow.changerequest.apply-call-failed id={} reason={}", payload.changeRequestId(), e.getClass().getSimpleName());
            return ApplyResult.failed("Owner not reachable (" + e.getClass().getSimpleName() + ")");
        }
    }
}
