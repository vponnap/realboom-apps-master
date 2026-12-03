package com.railcab.franchise.adapter.out.wallet;



import com.railcab.franchise.common.money.Money;
import com.railcab.franchise.common.money.MoneyDefaults;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.config.WalletProperties;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.commission.SaleRefusedException;
import com.railcab.franchise.domain.commission.WalletPosting;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link WalletPosting} over Rider_WalletService's internal API, through the shared {@link ResilientCaller} (timeout,
 * bulkhead, circuit breaker, retry). The call carries the event id as its idempotency key, which the wallet honours, so it is
 * retried on a transient failure and repeating it credits nothing twice. The wallet being down surfaces as
 * {@code DownstreamUnavailableException} (the caller retries later), never as success. Every amount sent is {@code {code, value}}
 * (money stage 3) in the currency of what it pays (the deployment currency when that is not known); amounts read back are taken
 * in either that shape or the legacy bare number.
 */
@Component
class WalletPostingClient implements WalletPosting {

    private final WebClient client;
    private final ResilientCaller caller;
    private final ObjectMapper mapper;

    WalletPostingClient(WebClient.Builder builder, WalletProperties properties, @Qualifier("walletResilientCaller") ResilientCaller caller,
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
    public void creditShares(String tenantId, String appCode, String franchiseId, String eventId, List<Share> shares) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("appCode", appCode);
        body.put("franchiseId", franchiseId);
        body.put("eventId", eventId);
        body.put("shares", shares.stream().map(WalletPostingClient::shareBody).toList());
        String payload;
        try {
            payload = mapper.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("The wallet credit could not be written", e);
        }
        try {
            caller.callBlocking(() -> client.post().uri(WalletClientConstants.FRANCHISE_COMMISSIONS_PATH)
                    .header(WalletClientConstants.TENANT_HEADER, tenantId)
                    .header(WalletClientConstants.IDEMPOTENCY_KEY_HEADER, eventId)
                    .contentType(MediaType.APPLICATION_JSON).bodyValue(payload).retrieve().bodyToMono(String.class).defaultIfEmpty(""),
                    Idempotency.SAFE);
        } catch (WebClientResponseException e) {
            throw translate(e);
        }
    }

    @Override
    public void creditAgentAllocation(String tenantId, String appCode, String franchiseId, String memberId, String agentUserId,
                                      java.math.BigDecimal amount) {
        creditAgentAllocation(tenantId, appCode, franchiseId, memberId, agentUserId, amount, null);
    }

    @Override
    public void creditAgentAllocation(String tenantId, String appCode, String franchiseId, String memberId, String agentUserId,
                                      java.math.BigDecimal amount, String currency) {
        String payload = write(allocationBody(appCode, franchiseId, memberId, agentUserId, amount, currency));
        try {
            caller.callBlocking(() -> client.post().uri(WalletClientConstants.FRANCHISE_AGENT_ALLOCATIONS_PATH)
                    .header(WalletClientConstants.TENANT_HEADER, tenantId)
                    .header(WalletClientConstants.IDEMPOTENCY_KEY_HEADER, com.railcab.franchise.domain.wallet.AgentWalletConstants.IDEMPOTENCY_PREFIX + memberId)
                    .contentType(MediaType.APPLICATION_JSON).bodyValue(payload).retrieve().bodyToMono(String.class).defaultIfEmpty(""),
                    Idempotency.SAFE);
        } catch (WebClientResponseException e) {
            throw translate(e);
        }
    }

    @Override
    public void bookSale(String tenantId, Sale sale) {
        String payload = write(saleBody(sale));
        try {
            caller.callBlocking(() -> client.post().uri(WalletClientConstants.SALES_PATH)
                    .header(WalletClientConstants.TENANT_HEADER, tenantId)
                    .header(WalletClientConstants.IDEMPOTENCY_KEY_HEADER, WalletClientConstants.SALE_KEY_PREFIX + sale.eventId())
                    .contentType(MediaType.APPLICATION_JSON).bodyValue(payload).retrieve().bodyToMono(String.class).defaultIfEmpty(""),
                    Idempotency.SAFE);
        } catch (WebClientResponseException e) {
            String code = errorCode(e);
            if (code != null && WalletClientConstants.FINAL_SALE_REFUSALS.contains(code)) {
                throw new SaleRefusedException(code, "The wallet refused sale " + sale.eventId() + " with " + code);
            }
            throw translate(e);
        }
    }

    @Override
    public void refundSale(String tenantId, SaleRefund refund) {
        String payload = write(saleRefundBody(refund));
        try {
            caller.callBlocking(() -> client.post().uri(WalletClientConstants.SALE_REFUNDS_PATH)
                    .header(WalletClientConstants.TENANT_HEADER, tenantId)
                    .header(WalletClientConstants.IDEMPOTENCY_KEY_HEADER, WalletClientConstants.SALE_REFUND_KEY_PREFIX + refund.refundEventId())
                    .contentType(MediaType.APPLICATION_JSON).bodyValue(payload).retrieve().bodyToMono(String.class).defaultIfEmpty(""),
                    Idempotency.SAFE);
        } catch (WebClientResponseException e) {
            String code = errorCode(e);
            if (code != null && WalletClientConstants.FINAL_SALE_REFUSALS.contains(code)) {
                throw new SaleRefusedException(code, "The wallet refused refund " + refund.refundEventId() + " with " + code);
            }
            throw translate(e);
        }
    }

    /** A sale refund as the wallet's internal contract reads it ({@code POST /internal/sales/refunds}). */
    static Map<String, Object> saleRefundBody(SaleRefund refund) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("appCode", refund.appCode());
        body.put("saleEventId", refund.saleEventId());
        body.put("refundEventId", refund.refundEventId());
        body.put("amount", money(refund.amount(), refund.currency()));
        body.put("shares", refund.shares().stream().map(s -> saleShareBody(s, refund.currency())).toList());
        return body;
    }

    @Override
    public List<BookedSale> bookedSales(String tenantId, List<String> eventIds) {
        String payload = write(Map.of("eventIds", eventIds));
        String answer = caller.callBlocking(() -> client.post().uri(WalletClientConstants.SALE_LOOKUPS_PATH)
                .header(WalletClientConstants.TENANT_HEADER, tenantId)
                .contentType(MediaType.APPLICATION_JSON).bodyValue(payload).retrieve().bodyToMono(String.class).defaultIfEmpty(""),
                Idempotency.SAFE);
        try {
            List<BookedSale> sales = new java.util.ArrayList<>();
            for (var node : mapper.readTree(answer).path("responseObject")) {
                List<SaleShare> shares = new java.util.ArrayList<>();
                for (var share : node.path("shares")) {
                    String userId = share.path("userId").asText("");
                    shares.add(new SaleShare(com.railcab.franchise.domain.commission.CommissionParty.valueOf(share.path("party").asText()),
                            userId.isEmpty() ? null : userId, amount(share.path("amount"))));
                }
                sales.add(new BookedSale(node.path("eventId").asText(), node.path("requestType").asText(), node.path("status").asText(),
                        amount(node.path("gross")), shares));
            }
            return sales;
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("The wallet's sales could not be read", e);
        }
    }

    /** A sale as the wallet's internal contract reads it ({@code POST /internal/sales}). */
    static Map<String, Object> saleBody(Sale sale) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("appCode", sale.appCode());
        body.put("requestType", sale.requestType());
        body.put("eventId", sale.eventId());
        body.put("gross", money(sale.gross(), sale.currency()));
        body.put("source", sale.source().name());
        if (sale.payerUserId() != null) {
            body.put("payerUserId", sale.payerUserId());
        }
        if (sale.channel() != null) {
            // how a CASH sale reached the provider (CASH or UPI), kept in the journal metadata
            body.put("channel", sale.channel());
        }
        body.put("shares", sale.shares().stream().map(s -> saleShareBody(s, sale.currency())).toList());
        // v2: the kind of event (the posting's event type), kept in the journal metadata
        body.put("eventType", sale.requestType());
        return body;
    }

    /**
     * One sale share as the wallet reads it: v2 ({@code partyType} + {@code partyId}, with the role in {@code party}) when the share
     * has a party type, else v1 ({@code party} + {@code userId}). No id: the wallet books the share as unassigned.
     */
    static Map<String, Object> saleShareBody(SaleShare s, String currency) {
        Map<String, Object> share = new LinkedHashMap<>();
        share.put("party", s.party().name());
        if (s.partyType() != null) {
            share.put("partyType", s.partyType().name());
            if (s.userId() != null) {
                share.put("partyId", s.userId());
            }
        } else if (s.userId() != null) {
            share.put("userId", s.userId());
        }
        share.put("amount", money(s.amount(), currency));
        return share;
    }

    /** An amount as the wallet reads it: {@code {code, value}} in {@code currency}, or the deployment currency when that is null. */
    static Money money(java.math.BigDecimal amount, String currency) {
        return Money.of(amount, currency == null || currency.isBlank() ? MoneyDefaults.currency() : currency);
    }

    /** An amount the wallet answered: {@code {code, value}} or a legacy bare number or numeric string; missing is zero. */
    static java.math.BigDecimal amount(com.fasterxml.jackson.databind.JsonNode node) {
        com.fasterxml.jackson.databind.JsonNode value = node != null && node.isObject() ? node.path(WalletClientConstants.MONEY_VALUE_FIELD) : node;
        if (value == null || value.isMissingNode() || value.isNull()) {
            return java.math.BigDecimal.ZERO;
        }
        return value.isNumber() ? value.decimalValue() : new java.math.BigDecimal(value.asText().trim());
    }

    /** The wallet's {@code errorCode} in an error answer, or null when the body has none. */
    private String errorCode(WebClientResponseException e) {
        try {
            var node = mapper.readTree(e.getResponseBodyAsString());
            return node.hasNonNull(WalletClientConstants.ERROR_CODE_FIELD) ? node.get(WalletClientConstants.ERROR_CODE_FIELD).asText() : null;
        } catch (JsonProcessingException | RuntimeException ignored) {
            return null;
        }
    }

    /** An agent's allocation as the wallet's internal contract reads it. */
    static Map<String, Object> allocationBody(String appCode, String franchiseId, String memberId, String agentUserId, java.math.BigDecimal amount,
                                              String currency) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("userId", agentUserId);
        body.put("appCode", appCode);
        body.put("franchiseId", franchiseId);
        body.put("memberId", memberId);
        body.put("amount", money(amount, currency));
        return body;
    }

    private String write(Map<String, Object> body) {
        try {
            return mapper.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("The wallet credit could not be written", e);
        }
    }

    /** One share as the wallet's internal contract reads it; planId and planVersion are optional and left out when unknown. */
    static Map<String, Object> shareBody(Share share) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("userId", share.userId());
        body.put("party", share.party().name());
        body.put("amount", money(share.amount(), share.currency()));
        if (share.planId() != null) {
            body.put("planId", share.planId());
        }
        if (share.planVersion() != null) {
            body.put("planVersion", share.planVersion());
        }
        return body;
    }

    /** A 4xx is the wallet's real answer (a conflict stays one); anything else is our own setup being wrong. */
    private static RuntimeException translate(WebClientResponseException e) {
        String message = "The wallet refused the credit with " + e.getStatusCode().value();
        HttpStatus status = HttpStatus.resolve(e.getStatusCode().value());
        if (status == HttpStatus.CONFLICT) {
            return FranchiseException.conflict(message);
        }
        if (status == HttpStatus.BAD_REQUEST || status == HttpStatus.UNPROCESSABLE_CONTENT) {
            return FranchiseException.invalid(message);
        }
        return new IllegalStateException(message, e);
    }
}
