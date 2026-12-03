package com.rider.admin.integration.ride;



import com.rider.admin.shared.money.Money;
import com.rider.admin.shared.money.MoneyJson;
import com.rider.admin.shared.money.MoneyDefaults;
import java.math.BigDecimal;
import com.rider.admin.integration.IntegrationConstants;
import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.resilient.ResilientCaller;
import com.rider.admin.integration.InternalApiErrors;
import com.rider.admin.integration.resilience.DownstreamDefaults;
import com.rider.admin.integration.resilience.ResilientCallers;
import com.rider.admin.ride.dto.BookingRideView;
import com.rider.admin.shared.dto.PageResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import com.rider.admin.shared.time.JsonTimestamps;
import com.rider.admin.shared.time.TolerantTimestamps;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Rider_RideService's service-authenticated admin API (/api/v1/internal/admin/rides). Uses the
 * rideServiceWebClient bean, which sends X-Rider-Service-Token -- /api/v1/internal/** rejects
 * requests without it.
 */
@Component
public class RideServiceClient {


    private final WebClient webClient;
    private final ResilientCaller caller;
    private final Clock legacyClock;

    public RideServiceClient(@Qualifier("rideServiceWebClient") WebClient webClient, ResilientCallers callers,
                             Clock legacyClock) {
        this.webClient = webClient;
        this.legacyClock = legacyClock;
        this.caller = callers.get(DownstreamDefaults.RIDE);
    }

    public PageResponse<BookingRideView> findAll(Map<String, Object> parameters) {
        JsonNode page = InternalApiErrors.get(IntegrationConstants.RIDE_SERVICE, caller, () -> webClient.get().uri(builder -> {
            builder.path(IntegrationConstants.RIDES_PATH);
            parameters.forEach((key, value) -> { if (value != null) builder.queryParam(key, value); });
            return builder.build();
        }).retrieve().bodyToMono(JsonNode.class));
        PageResponse<BookingRideView> result = new PageResponse<>();
        var content = new ArrayList<BookingRideView>();
        if (page != null) page.path("content").forEach(node -> content.add(toView(node)));
        result.setContent(content);
        result.setTotalElements(page == null ? 0 : page.path("totalElements").asLong());
        result.setTotalPages(page == null ? 0 : page.path("totalPages").asInt());
        result.setCurrentPage(page == null ? 0 : page.path("currentPage").asInt());
        result.setPageSize(page == null ? parameters.getOrDefault("size", 20) instanceof Number n ? n.intValue() : 20 : page.path("pageSize").asInt());
        result.setFirst(result.getCurrentPage() == 0);
        result.setLast(result.getTotalPages() == 0 || result.getCurrentPage() + 1 >= result.getTotalPages());
        return result;
    }

    /**
     * Every ride created in [from, to] (either bound may be null), as raw RideService RideResponse
     * JSON, paging through the 100-per-page internal list. Used by analytics/finance, which
     * aggregate in memory the same way they did over the Mongo collections.
     */
    public List<JsonNode> findAllRaw(Instant from, Instant to) {
        List<JsonNode> rides = new ArrayList<>();
        int page = 0;
        while (true) {
            final int current = page;
            JsonNode body = InternalApiErrors.get(IntegrationConstants.RIDE_SERVICE, caller, () -> webClient.get().uri(builder -> {
                builder.path(IntegrationConstants.RIDES_PATH).queryParam("page", current).queryParam("size", IntegrationConstants.RIDE_MAX_PAGE);
                if (from != null) builder.queryParam("from", from);
                if (to != null) builder.queryParam("to", to);
                return builder.build();
            }).retrieve().bodyToMono(JsonNode.class));
            if (body == null) break;
            body.path("content").forEach(rides::add);
            if (++page >= body.path("totalPages").asInt()) break;
        }
        return rides;
    }

    /**
     * Ride counts by status and cancelledBy for rides created in [from, to] (either bound may be null), counted by
     * RideService in one query, so callers that only need counts do not page through every ride.
     */
    public List<RideStatusCount> statusCounts(Instant from, Instant to) {
        List<RideStatusCount> counts = InternalApiErrors.get(IntegrationConstants.RIDE_SERVICE, caller, () -> webClient.get().uri(builder -> {
            builder.path(IntegrationConstants.RIDE_STATUS_COUNTS_PATH);
            if (from != null) builder.queryParam("from", from);
            if (to != null) builder.queryParam("to", to);
            return builder.build();
        }).retrieve().bodyToMono(new ParameterizedTypeReference<List<RideStatusCount>>() { }));
        return counts == null ? List.of() : counts;
    }

    /**
     * One row per day (oldest first, today last, zero-filled) of rides requested, completed, cancelled and the fare of the completed
     * ones, for the caller's organization. RideService answers from its stored daily rollup.
     *
     * @param days how many days, today included; null lets RideService use its default
     */
    public List<RideTrendPoint> trend(Integer days) {
        JsonNode body = InternalApiErrors.get(IntegrationConstants.RIDE_SERVICE, caller, () -> webClient.get().uri(builder -> {
            builder.path(IntegrationConstants.RIDE_TREND_PATH);
            if (days != null) builder.queryParam("days", days);
            return builder.build();
        }).retrieve().bodyToMono(JsonNode.class));
        return RideTrendPoints.read(body);
    }

    public BookingRideView findById(String rideId) {
        return toView(InternalApiErrors.get(IntegrationConstants.RIDE_SERVICE, caller, () -> webClient.get().uri(IntegrationConstants.RIDE_PATH, rideId)
                .retrieve().bodyToMono(JsonNode.class)));
    }

    public BookingRideView cancel(String rideId, String reason, String adminUserId) {
        return toView(post(rideId, "cancel", body("reason", reason, "adminUserId", adminUserId)));
    }

    public BookingRideView reassign(String rideId, String driverId, String reason, String adminUserId) {
        return toView(post(rideId, "reassign", body("driverId", driverId, "reason", reason, "adminUserId", adminUserId)));
    }

    public BookingRideView overrideFare(String rideId, Money amount, String reason, String adminUserId) {
        return toView(post(rideId, "override-fare", body("amount", amount, "reason", reason, "adminUserId", adminUserId)));
    }

    public BookingRideView overrideCancellationFee(String rideId, Money amount, String reason, String adminUserId) {
        return toView(post(rideId, "cancellation-fee", body("amount", amount, "reason", reason, "adminUserId", adminUserId)));
    }

    public BookingRideView forceComplete(String rideId, Money finalFare, String reason, String adminUserId) {
        return toView(post(rideId, "force-complete", body("finalFare", finalFare, "reason", reason, "adminUserId", adminUserId)));
    }

    /** paymentStatus: SUCCESS/COMPLETED, FAILED or PENDING (RideService maps SUCCESS -> COMPLETED). */
    public void updatePaymentStatus(String rideId, String paymentStatus, String paymentMethod, String adminUserId) {
        post(rideId, "payment-status", body("paymentStatus", paymentStatus, "paymentMethod", paymentMethod, "adminUserId", adminUserId));
    }

    private JsonNode post(String rideId, String action, Map<String, Object> body) {
        return InternalApiErrors.post(IntegrationConstants.RIDE_SERVICE, caller, () -> webClient.post().uri(IntegrationConstants.RIDE_PATH + "/" + action, rideId)
                .bodyValue(body).retrieve().bodyToMono(JsonNode.class));
    }

    private static Map<String, Object> body(Object... pairs) {
        Map<String, Object> map = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            if (pairs[i + 1] != null) map.put((String) pairs[i], pairs[i + 1]);
        }
        return map;
    }

    private BookingRideView toView(JsonNode node) {
        if (node == null || node.isMissingNode()) return null;
        String code = rideCurrency(node);
        Money finalFare = MoneyJson.read(node, "finalFare", code);
        Money estimated = MoneyJson.read(node, "estimatedFare", code);
        Money fare = finalFare != null ? finalFare : estimated != null ? estimated : Money.of(BigDecimal.ZERO, code);
        return BookingRideView.builder()
                .rideId(text(node, "id")).userId(text(node, "customerId")).driverId(text(node, "driverId"))
                .user(person(text(node, "customerId"))).driver(person(text(node, "driverId")))
                .distanceKm(number(node, "distanceKm"))
                .startedAt(date(node, "startedAt")).completedAt(date(node, "completedAt"))
                .pickupLocation(text(node, "pickupAddress")).dropLocation(text(node, "dropAddress"))
                .pickupLat(number(node, "pickupLat")).pickupLng(number(node, "pickupLng"))
                .dropLat(number(node, "dropLat")).dropLng(number(node, "dropLng"))
                .vehicleType(text(node, "vehicleType")).fareAmount(estimated)
                .totalAmount(fare).status(toUiStatus(text(node, "status")))
                .otpVerified(node.path("otpVerified").isBoolean() ? node.path("otpVerified").asBoolean() : null)
                .createdAt(date(node, "createdAt")).scheduledAt(date(node, "scheduledAt"))
                .cancellationFee(MoneyJson.read(node, "cancellationFee", code))
                .cancellationReason(text(node, "cancellationReason")).source("rider_ride_postgres").build();
    }

    /** The ride's currency: the code of its first amount object, the legacy {@code currency} field, or the deployment one. */
    private static String rideCurrency(JsonNode node) {
        for (String field : new String[] {"finalFare", "estimatedFare", "cancellationFee"}) {
            JsonNode code = node.path(field).path("code");
            if (code.isTextual() && !code.asText().isBlank()) {
                return code.asText();
            }
        }
        String legacy = text(node, "currency");
        return legacy != null && !legacy.isBlank() ? legacy : MoneyDefaults.currency();
    }

    /** RideService carries only ids; names and phones belong to UAM/Customer, so the person has an id and nothing else. */
    private static BookingRideView.Person person(String id) {
        return id == null ? null : BookingRideView.Person.builder().id(id).build();
    }

    private static String text(JsonNode node, String field) { return node.path(field).isNull() || node.path(field).isMissingNode() ? null : node.path(field).asText(); }
    private static Double number(JsonNode node, String field) { return node.path(field).isNumber() ? node.path(field).asDouble() : null; }
    /**
     * RideService serialises LocalDateTime as an array ([2026,10,10,22,11,13,92248422]) or as zone-less ISO text (both
     * are legacy-zone wall-clock and are returned as written); an offset / Z value, should Ride send one later, is
     * converted to the legacy zone. A missing, null, blank or unreadable value is null rather than a parse failure.
     */
    LocalDateTime date(JsonNode node, String field) {
        java.time.ZoneId legacyZone = legacyClock.getZone();
        return TolerantTimestamps.toLegacyLocalDateTime(JsonTimestamps.raw(node, field), legacyZone, legacyZone);
    }

    /** RideService RideStatus -> the admin UI's status vocabulary. */
    public static String toUiStatus(String status) {
        if (status == null) return "pending";
        return switch (status) {
            case "SCHEDULED" -> "scheduled";
            case "RIDE_COMPLETED", "PAYMENT_PENDING", "PAYMENT_COMPLETED", "PAYMENT_FAILED", "CLOSED" -> "completed";
            case "CANCELLED", "EXPIRED", "NO_DRIVER" -> "cancelled";
            case "CREATED" -> "pending";
            default -> "in_progress";
        };
    }
}
