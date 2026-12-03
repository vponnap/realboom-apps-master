package com.rider.admin.ridedispute.adapter.out.ride;


import com.rider.admin.shared.money.Money;
import com.rider.admin.shared.money.MoneyDefaults;
import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.resilient.ResilientCaller;
import com.rider.admin.integration.IntegrationConstants;
import com.rider.admin.integration.InternalApiErrors;
import com.rider.admin.integration.resilience.DownstreamDefaults;
import com.rider.admin.integration.resilience.ResilientCallers;
import com.rider.admin.ridedispute.domain.DisputeStatus;
import com.rider.admin.ridedispute.domain.DisputedRide;
import com.rider.admin.ridedispute.domain.DisputedRidePage;
import com.rider.admin.ridedispute.domain.ResolveDisputeCommand;
import com.rider.admin.ridedispute.domain.RideDisputeGateway;
import com.rider.admin.shared.exception.riderException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Clock;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * RideService's service-authenticated dispute API ({@code /api/v1/internal/admin/rides/disputes} and
 * {@code .../{id}/dispute}). Uses the rideServiceWebClient bean (service token, correlation id and tenant forwarded).
 * The list is a read and may be retried; the PATCH is a write without an idempotency key and is never retried.
 */
@Component
public class RideServiceDisputeClient implements RideDisputeGateway {

    private final WebClient webClient;
    private final ResilientCaller caller;
    private final ZoneId sourceZone;

    public RideServiceDisputeClient(@Qualifier("rideServiceWebClient") WebClient webClient, ResilientCallers callers,
                                    Clock legacyClock) {
        this.webClient = webClient;
        this.caller = callers.get(DownstreamDefaults.RIDE);
        this.sourceZone = legacyClock.getZone();
    }

    @Override
    public DisputedRidePage findDisputes(DisputeStatus status, int page, int size) {
        JsonNode body = InternalApiErrors.get(IntegrationConstants.RIDE_SERVICE, caller, () -> webClient.get()
                .uri(builder -> builder.path(IntegrationConstants.RIDE_DISPUTES_PATH)
                        .queryParam("status", status.name())
                        .queryParam("page", page)
                        .queryParam("size", size)
                        .build())
                .retrieve().bodyToMono(JsonNode.class));
        if (body == null) {
            return new DisputedRidePage(List.of(), 0, 0, page, size);
        }
        if (!body.isObject()) {
            throw unreadable();
        }
        List<DisputedRide> content = new ArrayList<>();
        body.path("content").forEach(node -> content.add(toRide(node)));
        return new DisputedRidePage(content,
                body.path("totalElements").asLong(content.size()),
                body.path("totalPages").asInt(content.isEmpty() ? 0 : 1),
                firstInt(body, page, "currentPage", "number", "page"),
                firstInt(body, size, "pageSize", "size"));
    }

    @Override
    public DisputedRide resolve(ResolveDisputeCommand command) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("resolution", command.resolution().name());
        if (command.finalFare() != null) {
            payload.put("finalFare", Money.of(command.finalFare(),
                    command.finalFareCurrency() != null ? command.finalFareCurrency() : MoneyDefaults.currency()));
        }
        payload.put("note", command.note());
        JsonNode body = InternalApiErrors.post(IntegrationConstants.RIDE_SERVICE, caller, () -> webClient.patch()
                .uri(IntegrationConstants.RIDE_DISPUTE_PATH, command.rideId())
                .headers(headers -> {
                    if (command.actorUserId() != null && !command.actorUserId().isBlank()) {
                        headers.set(IntegrationConstants.USER_ID_HEADER, command.actorUserId());
                    }
                })
                .bodyValue(payload)
                .retrieve().bodyToMono(JsonNode.class));
        if (body == null || !body.isObject()) {
            throw unreadable();
        }
        return toRide(body);
    }

    private DisputedRide toRide(JsonNode node) {
        return new DisputedRide(
                RideJsonFields.text(node, "id"),
                RideJsonFields.text(node, "status"),
                RideJsonFields.text(node, "cityCode"),
                RideJsonFields.text(node, "vehicleType"),
                RideJsonFields.text(node, "customerId"),
                RideJsonFields.text(node, "driverId"),
                RideJsonFields.text(node, "pickupAddress"),
                RideJsonFields.text(node, "dropAddress"),
                RideJsonFields.decimal(node, "pickupLat"),
                RideJsonFields.decimal(node, "pickupLng"),
                RideJsonFields.decimal(node, "dropLat"),
                RideJsonFields.decimal(node, "dropLng"),
                RideJsonFields.decimal(node, "actualDropLat"),
                RideJsonFields.decimal(node, "actualDropLng"),
                RideJsonFields.money(node, "estimatedFare"),
                RideJsonFields.money(node, "finalFare"),
                RideJsonFields.money(node, "waitingCharge"),
                RideJsonFields.currency(node, "finalFare", "estimatedFare", "waitingCharge"),
                RideJsonFields.text(node, "paymentMethod"),
                RideJsonFields.text(node, "paymentStatus"),
                RideJsonFields.text(node, "disputeStatus"),
                RideJsonFields.text(node, "disputeReason"),
                RideJsonFields.instant(node, "disputeOpenedAt", sourceZone),
                RideJsonFields.instant(node, "disputeResolvedAt", sourceZone),
                RideJsonFields.text(node, "disputeResolvedBy"),
                RideJsonFields.text(node, "disputeNote"),
                RideJsonFields.instant(node, "earlyDropRequestedAt", sourceZone),
                RideJsonFields.instant(node, "createdAt", sourceZone),
                RideJsonFields.instant(node, "arrivedAtPickupAt", sourceZone),
                RideJsonFields.instant(node, "startedAt", sourceZone),
                RideJsonFields.instant(node, "completedAt", sourceZone));
    }

    private static int firstInt(JsonNode body, int fallback, String... fields) {
        for (String field : fields) {
            if (body.path(field).isNumber()) {
                return body.path(field).asInt();
            }
        }
        return fallback;
    }

    private static riderException unreadable() {
        return new riderException(IntegrationConstants.RIDE_SERVICE + " sent an answer Admin could not read",
                HttpStatus.BAD_GATEWAY);
    }
}
