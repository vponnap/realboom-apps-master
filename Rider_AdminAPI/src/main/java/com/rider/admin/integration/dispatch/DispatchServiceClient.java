package com.rider.admin.integration.dispatch;

import com.rider.admin.integration.IntegrationConstants;
import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.resilient.ResilientCaller;
import com.rider.admin.integration.InternalApiErrors;
import com.rider.admin.integration.resilience.DownstreamDefaults;
import com.rider.admin.integration.resilience.ResilientCallers;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Rider_DispatchService's service-authenticated admin API (/api/v1/internal/admin). Dispatch owns
 * the operational driver (status OFFLINE/AVAILABLE/.../SUSPENDED, online flag, vehicle) and the
 * driver ride-request events used for acceptance rates.
 */
@Component
public class DispatchServiceClient {


    private final WebClient webClient;
    private final ResilientCaller caller;

    public DispatchServiceClient(@Qualifier("dispatchServiceWebClient") WebClient webClient, ResilientCallers callers) {
        this.webClient = webClient;
        this.caller = callers.get(DownstreamDefaults.DISPATCH);
    }

    /** DriverResponse JSON for each id that exists (unknown ids are omitted), keyed by id. */
    public Map<String, JsonNode> driversByIds(Collection<String> ids) {
        Map<String, JsonNode> out = new LinkedHashMap<>();
        for (List<String> batch : batches(ids)) {
            JsonNode body = InternalApiErrors.get(IntegrationConstants.DISPATCH_SERVICE, caller, () -> webClient.get()
                    .uri(b -> b.path(IntegrationConstants.DISPATCH_DRIVERS_PATH).queryParam("ids", String.join(",", batch)).build())
                    .retrieve().bodyToMono(JsonNode.class));
            if (body != null) body.forEach(d -> out.put(d.path("id").asText(), d));
        }
        return out;
    }

    /** DriverResponse JSON for each phone that has an operational record, keyed by phoneNumber. */
    public Map<String, JsonNode> driversByPhones(Collection<String> phones) {
        Map<String, JsonNode> out = new LinkedHashMap<>();
        for (List<String> batch : batches(phones)) {
            JsonNode body = InternalApiErrors.get(IntegrationConstants.DISPATCH_SERVICE, caller, () -> webClient.get()
                    .uri(b -> b.path(IntegrationConstants.DISPATCH_DRIVERS_PATH).queryParam("phones", String.join(",", batch)).build())
                    .retrieve().bodyToMono(JsonNode.class));
            if (body != null) body.forEach(d -> out.put(d.path("phoneNumber").asText(), d));
        }
        return out;
    }

    /** One page of every operational driver ({content[], totalElements}), newest first; {@code search} is optional. */
    public JsonNode driversPage(String search, int page, int size) {
        return InternalApiErrors.get(IntegrationConstants.DISPATCH_SERVICE, caller, () -> webClient.get().uri(b -> {
            b.path(IntegrationConstants.DISPATCH_DRIVERS_PAGE_PATH).queryParam("page", page).queryParam("size", size);
            if (search != null && !search.isBlank()) b.queryParam("search", search.trim());
            return b.build();
        }).retrieve().bodyToMono(JsonNode.class));
    }

    /** {driverId -> {offered, accepted, declined, expired}}; every requested id is present (zeros if none). */
    public Map<String, JsonNode> eventSummary(Collection<String> driverIds) {
        Map<String, JsonNode> out = new LinkedHashMap<>();
        for (List<String> batch : batches(driverIds)) {
            JsonNode body = InternalApiErrors.get(IntegrationConstants.DISPATCH_SERVICE, caller, () -> webClient.get()
                    .uri(b -> b.path(IntegrationConstants.DISPATCH_DRIVER_EVENTS_SUMMARY_PATH).queryParam("driverIds", String.join(",", batch)).build())
                    .retrieve().bodyToMono(JsonNode.class));
            if (body != null) body.forEach(s -> out.put(s.path("driverId").asText(), s));
        }
        return out;
    }

    /**
     * Creates or updates DispatchService's operational driver record for this phone number.
     * {@code active}: true = approved/reactivated (SUSPENDED/new -> OFFLINE), false = suspended
     * (-> SUSPENDED, offline), null = no status change. Every other field is optional; null on
     * an existing driver leaves that field unchanged (first-write-wins on create). Best-effort:
     * DispatchService being unreachable never blocks an admin-side driver lifecycle transition,
     * it only means ride-matching eligibility will lag until the next successful sync.
     */
    public Optional<JsonNode> upsertByPhone(String phoneNumber, String name, String email,
                                             String vehicleType, String vehicleNumber, Boolean active) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("phoneNumber", phoneNumber);
        if (name != null) body.put("name", name);
        if (email != null) body.put("email", email);
        if (vehicleType != null) body.put("vehicleType", vehicleType);
        if (vehicleNumber != null) body.put("vehicleNumber", vehicleNumber);
        if (active != null) body.put("active", active);
        try {
            return Optional.ofNullable(InternalApiErrors.post(IntegrationConstants.DISPATCH_SERVICE, caller, () -> webClient.put()
                    .uri(IntegrationConstants.DISPATCH_DRIVERS_BY_PHONE_PATH)
                    .bodyValue(body)
                    .retrieve().bodyToMono(JsonNode.class)));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    /** {total, byStatus{...}, online, createdBetween} -- createdBetween counts drivers created in [from, to]. */
    public JsonNode stats(Instant createdFrom, Instant createdTo) {
        return InternalApiErrors.get(IntegrationConstants.DISPATCH_SERVICE, caller, () -> webClient.get().uri(b -> {
            b.path(IntegrationConstants.DISPATCH_DRIVERS_STATS_PATH);
            if (createdFrom != null) b.queryParam("createdFrom", createdFrom);
            if (createdTo != null) b.queryParam("createdTo", createdTo);
            return b.build();
        }).retrieve().bodyToMono(JsonNode.class));
    }

    private static List<List<String>> batches(Collection<String> values) {
        List<String> distinct = values.stream().filter(v -> v != null && !v.isBlank()).distinct().toList();
        List<List<String>> out = new ArrayList<>();
        for (int i = 0; i < distinct.size(); i += IntegrationConstants.DISPATCH_MAX_BATCH) {
            out.add(distinct.subList(i, Math.min(i + IntegrationConstants.DISPATCH_MAX_BATCH, distinct.size())));
        }
        return out;
    }
}
