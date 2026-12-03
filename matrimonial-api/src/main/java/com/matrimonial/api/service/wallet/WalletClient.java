package com.matrimonial.api.service.wallet;



import com.matrimonial.api.util.MoneyJson;
import com.matrimonial.api.util.MoneyDefaults;
import com.matrimonial.api.util.Money;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matrimonial.api.config.WalletProperties;
import com.matrimonial.api.exception.WalletRequestRejectedException;
import com.matrimonial.api.exception.WalletUnavailableException;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Outbound adapter for Rider_WalletService's internal API (service token only). Follows this service's existing
 * outbound pattern (a synchronous {@link RestClient} with explicit timeouts, configured in WalletClientConfig) and
 * adds the platform resilience rules by hand:
 * <ul>
 *   <li>every call here is idempotent (value-moving calls carry an Idempotency-Key, agent links are idempotent by
 *       contract), so transient failures (I/O, timeout, 429/502/503/504) are retried with exponential backoff and
 *       jitter, up to {@code app.wallet.max-attempts};</li>
 *   <li>4xx answers are real answers: never retried, surfaced as {@link WalletRequestRejectedException} with the
 *       wallet's error code;</li>
 *   <li>everything else (outage, 5xx, retries exhausted) is {@link WalletUnavailableException} (503), never an empty
 *       "success".</li>
 * </ul>
 * The correlation id (from MDC, or a new one) is sent on every call, the same one on every attempt.
 */
@Slf4j
public class WalletClient {

    private final RestClient restClient;
    private final WalletProperties properties;
    private final ObjectMapper objectMapper;

    public WalletClient(RestClient restClient, WalletProperties properties, ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    /** POST /internal/consume. INSUFFICIENT_BALANCE arrives as a {@link WalletRequestRejectedException}. */
    public WalletJournal consume(String userId, Money amount, String referenceType, String referenceId,
                                 String description, String idempotencyKey) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("userId", userId);
        body.put("appCode", properties.getAppCode());
        body.put("amount", amount);
        body.put("referenceType", referenceType);
        body.put("referenceId", referenceId);
        if (description != null) {
            body.put("description", description);
        }
        return journalOf(post(WalletConstants.CONSUME_PATH, body, idempotencyKey));
    }

    /** POST /internal/refunds of (part of) a consume. */
    public WalletJournal refund(String originalJournalId, Money amount, String reason, String idempotencyKey) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("originalJournalId", originalJournalId);
        body.put("amount", amount);
        body.put("reason", reason);
        return journalOf(post(WalletConstants.REFUNDS_PATH, body, idempotencyKey));
    }

    /** POST /internal/grants (ADMIN_GRANT initiated by SERVICE). */
    public WalletJournal grant(String userId, Money amount, String reason, String referenceType,
                               String referenceId, String idempotencyKey) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("userId", userId);
        body.put("appCode", properties.getAppCode());
        body.put("amount", amount);
        body.put("reason", reason);
        body.put("referenceType", referenceType);
        body.put("referenceId", referenceId);
        return journalOf(post(WalletConstants.GRANTS_PATH, body, idempotencyKey));
    }

    /** POST /internal/offline-collections: money a staff member collected offline, held by them until handed over. */
    public WalletJournal recordOfflineCollection(String collectorUserId, Money amount, String note,
                                                 String referenceType, String referenceId, String idempotencyKey) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("collectorUserId", collectorUserId);
        body.put("appCode", properties.getAppCode());
        body.put("amount", amount);
        if (note != null) {
            body.put("note", note);
        }
        body.put("referenceType", referenceType);
        body.put("referenceId", referenceId);
        return journalOf(post(WalletConstants.OFFLINE_COLLECTIONS_PATH, body, idempotencyKey));
    }

    /** POST /internal/agent-links (idempotent: an existing ACTIVE link is returned unchanged). */
    public void linkAgent(String customerUserId, String agentUserId, String source) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("customerUserId", customerUserId);
        body.put("agentUserId", agentUserId);
        body.put("appCode", properties.getAppCode());
        body.put("source", source);
        post(WalletConstants.AGENT_LINKS_PATH, body, null);
    }

    /** POST /internal/agent-activations; returns null when the wallet paid no commission (no link or no rule). */
    public WalletJournal reportActivation(String customerUserId, String referenceId, String idempotencyKey) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("customerUserId", customerUserId);
        body.put("appCode", properties.getAppCode());
        body.put("referenceId", referenceId);
        return journalOf(post(WalletConstants.AGENT_ACTIVATIONS_PATH, body, idempotencyKey));
    }

    private JsonNode post(String path, Map<String, Object> body, String idempotencyKey) {
        String correlationId = correlationId();
        int attempts = Math.max(1, properties.getMaxAttempts());
        for (int attempt = 1; ; attempt++) {
            try {
                return send(path, body, idempotencyKey, correlationId);
            } catch (TransientWalletFailure failure) {
                if (attempt >= attempts) {
                    log.warn("Wallet {} failed after {} attempt(s), correlationId={}: {}", path, attempt,
                            correlationId, failure.getMessage());
                    throw new WalletUnavailableException(path + ": " + failure.getMessage(), failure);
                }
                log.info("Wallet {} attempt {} failed transiently ({}), retrying, correlationId={}", path, attempt,
                        failure.getMessage(), correlationId);
                pause(backoff(attempt));
            }
        }
    }

    private JsonNode send(String path, Map<String, Object> body, String idempotencyKey, String correlationId) {
        try {
            return restClient.post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .headers(headers -> headers(headers, idempotencyKey, correlationId))
                    .body(body)
                    .exchange((request, response) -> {
                        int status = response.getStatusCode().value();
                        JsonNode json = readJson(response.getBody().readAllBytes());
                        if (response.getStatusCode().is2xxSuccessful()) {
                            return json.path(WalletConstants.RESPONSE_OBJECT_FIELD);
                        }
                        if (WalletConstants.RETRYABLE_STATUSES.contains(status)) {
                            throw new TransientWalletFailure("HTTP " + status, null);
                        }
                        if (response.getStatusCode().is4xxClientError()) {
                            throw new WalletRequestRejectedException(status,
                                    text(json, WalletConstants.ERROR_CODE_FIELD), text(json, WalletConstants.MESSAGE_FIELD));
                        }
                        throw new WalletUnavailableException(path + " answered HTTP " + status, null);
                    });
        } catch (RestClientException e) {
            // connection refused, timeout, broken stream
            throw new TransientWalletFailure(e.getClass().getSimpleName() + ": " + e.getMessage(), e);
        }
    }

    private void headers(HttpHeaders headers, String idempotencyKey, String correlationId) {
        headers.set(WalletConstants.SERVICE_TOKEN_HEADER, properties.getServiceToken());
        headers.set(WalletConstants.SERVICE_NAME_HEADER, properties.getServiceName());
        headers.set(WalletConstants.CORRELATION_ID_HEADER, correlationId);
        if (idempotencyKey != null) {
            headers.set(WalletConstants.IDEMPOTENCY_KEY_HEADER, idempotencyKey);
        }
    }

    private JsonNode readJson(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return objectMapper.missingNode();
        }
        try {
            return objectMapper.readTree(bytes);
        } catch (IOException e) {
            return objectMapper.missingNode();
        }
    }

    private static String text(JsonNode json, String field) {
        JsonNode node = json.path(field);
        return node.isMissingNode() || node.isNull() ? null : node.asText();
    }

    private static WalletJournal journalOf(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        return new WalletJournal(text(node, "journalId"), text(node, "journalType"),
                MoneyJson.read(node, "totalAmount", MoneyDefaults.currency()),
                node.path("replayed").asBoolean(false));
    }

    private Duration backoff(int attempt) {
        long initial = properties.getRetryInitialBackoff().toMillis();
        if (initial <= 0) {
            return Duration.ZERO;
        }
        long exponential = Math.min(properties.getRetryMaxBackoff().toMillis(), initial << Math.min(attempt - 1, 10));
        long jittered = exponential / 2 + ThreadLocalRandom.current().nextLong(exponential / 2 + 1);
        return Duration.ofMillis(jittered);
    }

    /** Short, capped backoff between attempts (at most {@code app.wallet.retry-max-backoff}). */
    private static void pause(Duration duration) {
        if (duration.isZero()) {
            return;
        }
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new WalletUnavailableException("interrupted while retrying", e);
        }
    }

    private static String correlationId() {
        String fromMdc = MDC.get(WalletConstants.CORRELATION_ID_MDC_KEY);
        return fromMdc != null && !fromMdc.isBlank() ? fromMdc : UUID.randomUUID().toString();
    }

    /** A failure worth another attempt. */
    private static final class TransientWalletFailure extends RuntimeException {
        TransientWalletFailure(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
