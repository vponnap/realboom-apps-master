package com.railcab.franchise.adapter.out.wallet;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.UriBuilder;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.config.WalletProperties;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.earnings.EarningsOwnerType;
import com.railcab.franchise.domain.earnings.EarningsState;
import com.railcab.franchise.domain.earnings.WalletEarnings;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;

/**
 * {@link WalletEarnings} over Rider_WalletService, through the shared {@link ResilientCaller}. The reads use the internal earnings
 * API with the service token and the organization in {@code X-Tenant-Id}; they are GETs and retried on a transient failure. A payout
 * is asked on the person's behalf with their own bearer token (the wallet sends it for approval with the maker's identity) and the
 * caller's idempotency key, so a repeat answers the same payout and the call is retried too. The wallet being down surfaces as
 * {@code DownstreamUnavailableException} (503), never as an empty answer; a 4xx refusal becomes a {@link FranchiseException}.
 */
@Component
class WalletEarningsClient implements WalletEarnings {

    private final WebClient service;
    private final WebClient person;
    private final ResilientCaller caller;
    private final ObjectMapper mapper;

    WalletEarningsClient(WebClient.Builder builder, WalletProperties properties, @Qualifier("walletResilientCaller") ResilientCaller caller,
                         ObjectMapper mapper, @Value("${rider.internal.service-token}") String serviceToken) {
        this.service = builder.clone().baseUrl(properties.baseUrl())
                .defaultHeader(WalletEarningsConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .defaultHeader(WalletEarningsConstants.SERVICE_NAME_HEADER, properties.serviceName())
                .filter(CorrelationIdPropagation.filter())
                .build();
        this.person = builder.clone().baseUrl(properties.baseUrl()).filter(CorrelationIdPropagation.filter()).build();
        this.caller = caller;
        this.mapper = mapper;
    }

    @Override
    public Balance balance(String tenantId, EarningsOwnerType ownerType, String ownerId) {
        JsonNode body = read(tenantId, ownerType, ownerId, WalletEarningsConstants.BALANCE_SUFFIX, uri -> uri);
        JsonNode settled = body.path("settled");
        return new Balance(ownerType, ownerId, settled.path(WalletEarningsConstants.MONEY_CODE).asText(null), amount(settled),
                amount(body.path("pending")), amount(body.path("reserved")), amount(body.path("available")));
    }

    @Override
    public Paging.Result<Entry> entries(String tenantId, EarningsOwnerType ownerType, String ownerId, EarningsState state, LocalDate from,
                                        LocalDate to, Paging.Query page) {
        JsonNode body = read(tenantId, ownerType, ownerId, WalletEarningsConstants.ENTRIES_SUFFIX, uri -> {
            uri.queryParam("state", state == null ? EarningsState.AVAILABLE.name() : state.name())
                    .queryParam("page", page.page()).queryParam("size", page.size());
            if (from != null) {
                uri.queryParam("from", from.toString());
            }
            if (to != null) {
                uri.queryParam("to", to.toString());
            }
            return uri;
        });
        return page(body, page, WalletEarningsClient::entry);
    }

    @Override
    public Paging.Result<Payout> payouts(String tenantId, EarningsOwnerType ownerType, String ownerId, Paging.Query page) {
        JsonNode body = read(tenantId, ownerType, ownerId, WalletEarningsConstants.PAYOUTS_SUFFIX,
                uri -> uri.queryParam("page", page.page()).queryParam("size", page.size()));
        return page(body, page, WalletEarningsClient::payout);
    }

    @Override
    public Payout requestPayout(String tenantId, EarningsOwnerType ownerType, String ownerId, String callerToken, String idempotencyKey,
                                PayoutAsk ask) {
        Map<String, Object> amount = new LinkedHashMap<>();
        amount.put(WalletEarningsConstants.MONEY_CODE, ask.currency());
        amount.put(WalletEarningsConstants.MONEY_VALUE, ask.amount());
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("appCode", ask.appCode());
        request.put("amount", amount);
        if (ask.note() != null) {
            request.put("note", ask.note());
        }
        String payload = write(request);
        String body = call(() -> person.post().uri(uri -> ownerType == EarningsOwnerType.AGENT
                        ? uri.path(WalletEarningsConstants.AGENT_PAYOUTS_PATH).build()
                        : uri.path(WalletEarningsConstants.FRANCHISE_PAYOUTS_PATH).build(ownerId))
                .header(HttpHeaders.AUTHORIZATION, callerToken)
                .header(WalletEarningsConstants.IDEMPOTENCY_KEY_HEADER, idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON).bodyValue(payload).retrieve().bodyToMono(String.class).defaultIfEmpty(""));
        return payout(responseObject(body));
    }

    private JsonNode read(String tenantId, EarningsOwnerType ownerType, String ownerId, String suffix, Function<UriBuilder, UriBuilder> query) {
        String body = call(() -> service.get().uri(uri -> query.apply(uri.path(WalletEarningsConstants.EARNINGS_PATH + suffix))
                        .build(ownerType.name(), ownerId))
                .header(WalletEarningsConstants.TENANT_HEADER, tenantId)
                .accept(MediaType.APPLICATION_JSON).retrieve().bodyToMono(String.class).defaultIfEmpty(""));
        return responseObject(body);
    }

    private String call(java.util.function.Supplier<reactor.core.publisher.Mono<String>> request) {
        try {
            return caller.callBlocking(request, Idempotency.SAFE);
        } catch (WebClientResponseException e) {
            throw refusal(e);
        }
    }

    private JsonNode responseObject(String body) {
        try {
            JsonNode node = mapper.readTree(body == null || body.isBlank() ? "{}" : body);
            JsonNode object = node.path(WalletEarningsConstants.RESPONSE_OBJECT);
            if (object.isMissingNode() || object.isNull()) {
                // A 2xx without a body is not an answer: treat it as the wallet failing, never as "nothing earned".
                throw new IllegalStateException("The wallet answered without a body");
            }
            return object;
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("The wallet answer could not be read", e);
        }
    }

    private <T> Paging.Result<T> page(JsonNode body, Paging.Query page, Function<JsonNode, T> row) {
        List<T> items = new ArrayList<>();
        body.path(WalletEarningsConstants.CONTENT).forEach(node -> items.add(row.apply(node)));
        return new Paging.Result<>(items, body.path("page").asInt(page.page()), body.path("size").asInt(page.size()),
                body.path("totalElements").asLong(items.size()));
    }

    private static Entry entry(JsonNode n) {
        return new Entry(text(n, "entryId"), text(n, "journalId"), text(n, "journalType"), text(n, "direction"), amount(n.path("amount")),
                n.path("amount").path(WalletEarningsConstants.MONEY_CODE).asText(null), text(n, "appCode"), text(n, "postedAt"),
                text(n, "description"), text(n, "referenceType"), text(n, "referenceId"), text(n, "journalStatus"));
    }

    private static Payout payout(JsonNode n) {
        String ownerType = text(n, "ownerType");
        return new Payout(text(n, "payoutId"), ownerType == null ? null : EarningsOwnerType.valueOf(ownerType.toUpperCase(Locale.ROOT)),
                text(n, "ownerId"), text(n, "appCode"), amount(n.path("amount")), n.path("amount").path(WalletEarningsConstants.MONEY_CODE).asText(null),
                text(n, "status"), text(n, "note"), text(n, "statusReason"), text(n, "bankReference"), text(n, "createdAt"),
                n.path("replayed").asBoolean(false));
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? null : value.asText();
    }

    /** A wallet amount, {@code {code, value}} or a bare number; zero when absent. */
    static BigDecimal amount(JsonNode node) {
        JsonNode value = node != null && node.isObject() ? node.path(WalletEarningsConstants.MONEY_VALUE) : node;
        if (value == null || value.isMissingNode() || value.isNull()) {
            return BigDecimal.ZERO;
        }
        return value.isNumber() ? value.decimalValue() : new BigDecimal(value.asText());
    }

    private String write(Object body) {
        try {
            return mapper.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("The wallet request could not be written", e);
        }
    }

    /** A 4xx answer as the matching refusal, with the wallet's own message (it carries no personal data). */
    private RuntimeException refusal(WebClientResponseException e) {
        String message = WalletEarningsConstants.DEFAULT_REFUSAL;
        try {
            JsonNode node = mapper.readTree(e.getResponseBodyAsString());
            String text = node.path(WalletEarningsConstants.MESSAGE).asText("");
            String code = node.path(WalletEarningsConstants.ERROR_CODE).asText("");
            if (!text.isBlank()) {
                message = code.isBlank() ? text : code + ": " + text;
            }
        } catch (JsonProcessingException | RuntimeException ignored) {
            // the status alone decides the kind; the default message is used
        }
        HttpStatus status = HttpStatus.resolve(e.getStatusCode().value());
        if (status == HttpStatus.NOT_FOUND) {
            return FranchiseException.notFound(message);
        }
        if (status == HttpStatus.FORBIDDEN || status == HttpStatus.UNAUTHORIZED) {
            return FranchiseException.forbidden(message);
        }
        if (status == HttpStatus.CONFLICT) {
            return FranchiseException.conflict(message);
        }
        if (status != null && status.is4xxClientError()) {
            return FranchiseException.invalid(message);
        }
        return new IllegalStateException(message, e);
    }
}
