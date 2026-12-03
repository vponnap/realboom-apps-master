package com.rider.customerservice.client;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.railcab.resilient.TenantIdPropagation;
import com.rider.customerservice.client.dto.WalletApiResponse;
import com.rider.customerservice.client.dto.WalletBalanceResponse;
import com.rider.customerservice.client.dto.WalletGrantRequest;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.math.BigDecimal;

/**
 * Outbound client for Rider_WalletService's internal API (service token only). It also answers the account-deletion
 * guard's question "does this customer still hold money?" from the wallet, the only owner of balances.
 * A grant carries an idempotency key the
 * wallet honours, so it is {@link Idempotency#SAFE} to repeat. The organization is sent explicitly because the caller is
 * a scheduled job with no signed-in user to propagate it from.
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

    public void grant(String tenantId, WalletGrantRequest request, String idempotencyKey) {
        try {
            caller.callBlocking(() -> webClient.post()
                    .uri(ClientConstants.WALLET_GRANTS_PATH)
                    .headers(headers -> {
                        headers.set(ClientConstants.IDEMPOTENCY_KEY_HEADER, idempotencyKey);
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

    /**
     * The customer's money still in the wallet: spendable balance plus amounts held for open rides. The organization
     * comes from the signed-in caller's session (propagated by the client's filter). Any failure is thrown to the
     * caller, which must treat "unknown" as "not zero" (fail closed): an outage surfaces as
     * {@link com.railcab.resilient.DownstreamUnavailableException}, a 4xx as {@link WalletRejectedException}.
     */
    public BigDecimal getBalance(String userId) {
        try {
            WalletApiResponse<WalletBalanceResponse> response = caller.callBlocking(() -> webClient.get()
                    .uri(ClientConstants.WALLET_BALANCE_PATH, userId)
                    .retrieve()
                    .bodyToMono(new ParameterizedTypeReference<WalletApiResponse<WalletBalanceResponse>>() { }),
                    Idempotency.SAFE);
            if (response == null || response.responseObject() == null) {
                throw new WalletRejectedException(null, "Wallet returned an empty balance response");
            }
            return response.responseObject().total();
        } catch (WebClientResponseException e) {
            throw new WalletRejectedException(errorCodeOf(e), "Wallet answered HTTP " + e.getStatusCode().value());
        }
    }

    private String errorCodeOf(WebClientResponseException e) {
        try {
            String code = objectMapper.readTree(e.getResponseBodyAsString()).path(ClientConstants.WALLET_ERROR_CODE_FIELD).asText();
            return StringUtils.hasText(code) ? code : null;
        } catch (JsonProcessingException notJson) {
            return null;
        }
    }
}
