package com.matrimonial.api.service.search;

import com.matrimonial.api.util.ServiceCallConstants;
import com.fasterxml.jackson.databind.JsonNode;
import com.matrimonial.api.config.SearchProperties;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Queries Rider_SearchAPI ({@code POST /api/v1/search}) for member profiles. A read, so it is retried safely; an outage
 * surfaces as {@code DownstreamUnavailableException} rather than an empty result.
 */
@Component
public class ProfileSearchClient {

    /** One page of hits and how many profiles matched in all. */
    public record Result(List<ProfileSearchHit> hits, long total) {
    }

    private final WebClient webClient;
    private final ResilientCaller caller;
    private final String gatewayToken;

    public ProfileSearchClient(SearchProperties properties) {
        Duration timeout = Duration.ofMillis(Math.max(properties.getTimeoutMs(), ServiceCallConstants.MIN_CALL_TIMEOUT_MS));
        this.webClient = WebClient.builder().baseUrl(properties.getBaseUrl())
                .clientConnector(new ReactorClientHttpConnector(HttpClient.create().responseTimeout(timeout)))
                .filter(CorrelationIdPropagation.filter())
                .build();
        this.caller = new ResilientCaller(SearchConstants.SEARCH_CALLER, ResilienceProfile.defaults().withCallTimeout(timeout));
        this.gatewayToken = properties.getGatewayToken();
    }

    public Result search(List<ProfileSearchClause> clauses, int page, int size) {
        JsonNode response = caller.callBlocking(() -> {
            WebClient.RequestBodySpec request = webClient.post().uri(SearchConstants.SEARCH_PATH);
            if (gatewayToken != null && !gatewayToken.isBlank()) {
                request = request.header(ServiceCallConstants.GATEWAY_TOKEN_HEADER, gatewayToken);
            }
            return request.bodyValue(body(clauses, page, size)).retrieve().bodyToMono(JsonNode.class);
        }, Idempotency.SAFE);
        return parse(response);
    }

    static Map<String, Object> body(List<ProfileSearchClause> clauses, int page, int size) {
        List<Map<String, String>> conditions = new ArrayList<>();
        for (ProfileSearchClause clause : clauses) {
            Map<String, String> condition = new LinkedHashMap<>();
            condition.put("field", clause.field());
            condition.put("operator", clause.operator());
            condition.put("value", clause.value());
            conditions.add(condition);
        }
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("model", ProfileSearchFields.MODEL);
        query.put("group", Map.of("logic", "AND", "conditions", conditions));
        return Map.of("query", query, "page", page, "size", size);
    }

    static Result parse(JsonNode response) {
        JsonNode page = response == null ? null : response.path("responseObject");
        if (page == null || page.isMissingNode() || page.isNull()) {
            return new Result(List.of(), 0);
        }
        List<ProfileSearchHit> hits = new ArrayList<>();
        for (JsonNode doc : page.path("content")) {
            hits.add(new ProfileSearchHit(text(doc, "modelKey"), text(doc, ProfileSearchFields.FULL_NAME), text(doc, ProfileSearchFields.GENDER),
                    date(doc.get(ProfileSearchFields.DATE_OF_BIRTH)), text(doc, ProfileSearchFields.CITY), text(doc, ProfileSearchFields.STATE),
                    text(doc, ProfileSearchFields.COMMUNITY), text(doc, ProfileSearchFields.DIET), text(doc, ProfileSearchFields.PRIMARY_PHOTO_ID)));
        }
        return new Result(hits, page.path("totalElements").asLong(hits.size()));
    }

    private static String text(JsonNode doc, String field) {
        JsonNode value = doc.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    /** A stored date as a calendar day: an ISO instant, or a number of epoch milliseconds / seconds. */
    static LocalDate date(JsonNode value) {
        if (value == null || value.isNull()) {
            return null;
        }
        if (value.isNumber()) {
            double number = value.asDouble();
            long millis = number > 1e11 ? (long) number : (long) (number * 1000);
            return Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate();
        }
        return Instant.parse(value.asText()).atZone(ZoneOffset.UTC).toLocalDate();
    }
}
