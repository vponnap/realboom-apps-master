package com.railcab.franchise.adapter.out.wallet;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.config.WalletProperties;
import com.railcab.franchise.domain.reconciliation.WalletSaleJournals;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;

/**
 * {@link WalletSaleJournals} over Rider_WalletService's internal {@code /sales/lookups} (POST by event ids, GET by posting window),
 * through the shared {@link ResilientCaller}. Both are reads, so they are retried on a transient failure; Wallet being down surfaces
 * as {@code DownstreamUnavailableException}, never as an empty answer. Amounts are read in either the {@code {code, value}} shape or
 * a bare number.
 */
@Component
class WalletSaleJournalClient implements WalletSaleJournals {

    private final WebClient client;
    private final ResilientCaller caller;
    private final ObjectMapper mapper;

    WalletSaleJournalClient(WebClient.Builder builder, WalletProperties properties, @Qualifier("walletResilientCaller") ResilientCaller caller,
                            ObjectMapper mapper, @Value("${rider.internal.service-token}") String serviceToken) {
        this.client = builder.baseUrl(properties.baseUrl())
                .defaultHeader(WalletClientConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .defaultHeader(WalletClientConstants.SERVICE_NAME_HEADER, properties.serviceName())
                .filter(CorrelationIdPropagation.filter())
                .build();
        this.caller = caller;
        this.mapper = mapper;
    }

    @Override
    public List<Sale> byEventIds(String tenantId, List<String> eventIds) {
        if (eventIds.isEmpty()) {
            return List.of();
        }
        String payload;
        try {
            payload = mapper.writeValueAsString(Map.of("eventIds", eventIds));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("The sale lookup could not be written", e);
        }
        return sales(caller.callBlocking(() -> client.post().uri(WalletClientConstants.SALE_LOOKUPS_PATH)
                .header(WalletClientConstants.TENANT_HEADER, tenantId)
                .contentType(MediaType.APPLICATION_JSON).bodyValue(payload).retrieve().bodyToMono(String.class).defaultIfEmpty(""),
                Idempotency.SAFE));
    }

    @Override
    public List<Sale> postedBetween(String tenantId, Instant from, Instant to, int page, int size) {
        return sales(caller.callBlocking(() -> client.get().uri(uri -> uri.path(WalletClientConstants.SALE_LOOKUPS_PATH)
                        .queryParam("from", from.toString()).queryParam("to", to.toString())
                        .queryParam("page", page).queryParam("size", size).build())
                .header(WalletClientConstants.TENANT_HEADER, tenantId)
                .retrieve().bodyToMono(String.class).defaultIfEmpty(""), Idempotency.SAFE));
    }

    /** The sales in Wallet's answer envelope ({@code responseObject}: a list). */
    List<Sale> sales(String answer) {
        try {
            JsonNode root = mapper.readTree(answer == null ? "" : answer);
            if (root == null || !root.path("responseObject").isArray()) {
                throw new IllegalStateException("The wallet's sales answer has no list");
            }
            List<Sale> sales = new ArrayList<>();
            for (JsonNode node : root.path("responseObject")) {
                List<Share> shares = new ArrayList<>();
                for (JsonNode share : node.path("shares")) {
                    String userId = share.path("userId").asText("");
                    shares.add(new Share(share.path("party").asText(), userId.isEmpty() ? null : userId, amount(share.path("amount"))));
                }
                sales.add(new Sale(node.path("eventId").asText(), node.path("requestType").asText(), node.path("status").asText(),
                        amount(node.path("gross")), shares));
            }
            return sales;
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("The wallet's sales could not be read", e);
        }
    }

    private static BigDecimal amount(JsonNode node) {
        JsonNode value = node.isObject() ? node.path(WalletClientConstants.MONEY_VALUE_FIELD) : node;
        if (value.isMissingNode() || value.isNull()) {
            return null;
        }
        return value.isNumber() ? value.decimalValue() : new BigDecimal(value.asText());
    }
}
