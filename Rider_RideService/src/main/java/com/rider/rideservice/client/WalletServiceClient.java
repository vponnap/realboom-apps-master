package com.rider.rideservice.client;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.railcab.resilient.TenantIdPropagation;
import com.rider.rideservice.client.dto.WalletRideSettlementRequest;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * Outbound client for Rider_WalletService's internal API (service token only). A settlement carries an idempotency key
 * the wallet honours, so it is {@link Idempotency#SAFE} to repeat. The organization is sent explicitly because the
 * caller is a scheduled job with no signed-in user to propagate it from.
 *
 * <p>An outage surfaces as {@link com.railcab.resilient.DownstreamUnavailableException}; a 4xx as
 * {@link WalletRejectedException} with the wallet's error code.
 */
@Component
public class WalletServiceClient {

    private final WebClient webClient;
    private final ResilientCaller caller;
    private final ObjectMapper objectMapper;

    public WalletServiceClient(@Qualifier("walletServiceWebClient") WebClient webClient,
                               @Qualifier("walletResilientCaller") ResilientCaller caller,
                               ObjectMapper objectMapper) {
        this.webClient = webClient;
        this.caller = caller;
        this.objectMapper = objectMapper;
    }

    public void settleRide(String tenantId, WalletRideSettlementRequest request, String idempotencyKey) {
        try {
            caller.callBlocking(() -> webClient.post()
                    .uri(WalletClientConstants.RIDE_SETTLEMENTS_PATH)
                    .headers(headers -> {
                        headers.set(WalletClientConstants.IDEMPOTENCY_KEY_HEADER, idempotencyKey);
                        if (StringUtils.hasText(tenantId)) {
                            headers.set(TenantIdPropagation.HEADER, tenantId);
                        }
                    })
                    .bodyValue(request)
                    .retrieve()
                    .toBodilessEntity(), Idempotency.SAFE);
        } catch (WebClientResponseException e) {
            throw new WalletRejectedException(errorCodeOf(e), "Wallet answered HTTP " + e.getStatusCode().value());
        }
    }

    private String errorCodeOf(WebClientResponseException e) {
        try {
            String code = objectMapper.readTree(e.getResponseBodyAsString()).path(WalletClientConstants.ERROR_CODE_FIELD).asText();
            return StringUtils.hasText(code) ? code : null;
        } catch (JsonProcessingException notJson) {
            return null;
        }
    }
}
