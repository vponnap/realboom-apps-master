package com.rider.admin.integration.customer;

import com.rider.admin.integration.IntegrationConstants;
import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.resilient.ResilientCaller;
import com.rider.admin.integration.InternalApiErrors;
import com.rider.admin.integration.resilience.DownstreamDefaults;
import com.rider.admin.integration.resilience.ResilientCallers;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Rider_CustomerService's service-authenticated admin API. Only the driver-rating aggregate is
 * used: customer identities themselves are read from UAM.
 */
@Component
public class CustomerServiceClient {


    private final WebClient webClient;
    private final ResilientCaller caller;

    public CustomerServiceClient(@Qualifier("customerServiceWebClient") WebClient webClient, ResilientCallers callers) {
        this.webClient = webClient;
        this.caller = callers.get(DownstreamDefaults.CUSTOMER);
    }

    /** {driverId -> {averageRating, ratingCount}}; drivers with no ratings come back as 0 / 0. */
    public Map<String, JsonNode> driverRatings(Collection<String> driverIds) {
        List<String> distinct = driverIds.stream().filter(v -> v != null && !v.isBlank()).distinct().toList();
        Map<String, JsonNode> out = new LinkedHashMap<>();
        for (int i = 0; i < distinct.size(); i += IntegrationConstants.CUSTOMER_MAX_BATCH) {
            List<String> batch = new ArrayList<>(distinct.subList(i, Math.min(i + IntegrationConstants.CUSTOMER_MAX_BATCH, distinct.size())));
            JsonNode body = InternalApiErrors.get(IntegrationConstants.CUSTOMER_SERVICE, caller, () -> webClient.get()
                    .uri(b -> b.path(IntegrationConstants.CUSTOMER_DRIVER_RATINGS_PATH).queryParam("driverIds", String.join(",", batch)).build())
                    .retrieve().bodyToMono(JsonNode.class));
            if (body != null) body.forEach(r -> out.put(r.path("driverId").asText(), r));
        }
        return out;
    }
}
