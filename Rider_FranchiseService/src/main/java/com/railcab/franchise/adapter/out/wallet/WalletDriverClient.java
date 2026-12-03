package com.railcab.franchise.adapter.out.wallet;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.config.WalletProperties;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.subscription.DriverSubscriptionConstants;
import com.railcab.franchise.domain.subscription.DriverWallet;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;

/**
 * {@link DriverWallet} over Rider_WalletService's internal driver API, through the shared {@link ResilientCaller}, with the service
 * token and the organization in {@code X-Tenant-Id}. The balance is a GET; the cashback carries an idempotency key
 * ({@code promotion-credit:<eventId>}) and Wallet credits an event once, so both are retried on a transient failure. Wallet being down
 * surfaces as {@code DownstreamUnavailableException}, never as a zero balance; a 4xx answer is a {@link FranchiseException}.
 */
@Component
class WalletDriverClient implements DriverWallet {

    private final WebClient client;
    private final ResilientCaller caller;
    private final ObjectMapper mapper;

    WalletDriverClient(WebClient.Builder builder, WalletProperties properties, @Qualifier("walletResilientCaller") ResilientCaller caller,
                       ObjectMapper mapper, @Value("${rider.internal.service-token}") String serviceToken) {
        this.client = builder.clone().baseUrl(properties.baseUrl())
                .defaultHeader(WalletClientConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .defaultHeader(WalletClientConstants.SERVICE_NAME_HEADER, properties.serviceName())
                .filter(CorrelationIdPropagation.filter())
                .build();
        this.caller = caller;
        this.mapper = mapper;
    }

    @Override
    public Balance balance(String tenantId, String driverUserId) {
        try {
            String answer = caller.callBlocking(() -> client.get()
                    .uri(WalletClientConstants.DRIVER_EARNINGS_PATH, driverUserId)
                    .header(WalletClientConstants.TENANT_HEADER, tenantId)
                    .retrieve().bodyToMono(String.class).defaultIfEmpty(""), Idempotency.SAFE);
            JsonNode body = mapper.readTree(answer == null ? "" : answer).path(WalletClientConstants.RESPONSE_FIELD);
            if (body.isMissingNode() || body.isNull()) {
                throw new IllegalStateException("The wallet's driver balance answer has no body");
            }
            return new Balance(WalletPostingClient.amount(body.path("earnings")), WalletPostingClient.amount(body.path("dues")));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("The wallet's driver balance could not be read", e);
        } catch (WebClientResponseException e) {
            throw translate(e);
        }
    }

    @Override
    public void creditCashback(String tenantId, String appCode, String driverUserId, BigDecimal amount, String currency, String eventId) {
        String payload = write(promotionBody(appCode, driverUserId, amount, currency, eventId));
        try {
            caller.callBlocking(() -> client.post().uri(WalletClientConstants.DRIVER_PROMOTION_CREDITS_PATH)
                    .header(WalletClientConstants.TENANT_HEADER, tenantId)
                    .header(WalletClientConstants.IDEMPOTENCY_KEY_HEADER, WalletClientConstants.PROMOTION_CREDIT_KEY_PREFIX + eventId)
                    .contentType(MediaType.APPLICATION_JSON).bodyValue(payload).retrieve().bodyToMono(String.class).defaultIfEmpty(""),
                    Idempotency.SAFE);
        } catch (WebClientResponseException e) {
            throw translate(e);
        }
    }

    /** The cashback as Wallet's {@code POST /internal/drivers/promotion-credits} reads it. */
    static Map<String, Object> promotionBody(String appCode, String driverUserId, BigDecimal amount, String currency, String eventId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("driverUserId", driverUserId);
        body.put("appCode", appCode);
        body.put("amount", WalletPostingClient.money(amount, currency));
        body.put("reference", DriverSubscriptionConstants.CASHBACK_REFERENCE);
        body.put("eventId", eventId);
        return body;
    }

    private String write(Map<String, Object> body) {
        try {
            return mapper.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("The cashback could not be written", e);
        }
    }

    /** A 4xx is the wallet's real answer; anything else is our own setup being wrong. */
    private static RuntimeException translate(WebClientResponseException e) {
        String message = "The wallet refused the driver call with " + e.getStatusCode().value();
        HttpStatus status = HttpStatus.resolve(e.getStatusCode().value());
        if (status == HttpStatus.CONFLICT) {
            return FranchiseException.conflict(message);
        }
        if (status == HttpStatus.NOT_FOUND) {
            return FranchiseException.notFound(message);
        }
        if (status != null && status.is4xxClientError()) {
            return FranchiseException.invalid(message);
        }
        return new IllegalStateException(message, e);
    }
}
