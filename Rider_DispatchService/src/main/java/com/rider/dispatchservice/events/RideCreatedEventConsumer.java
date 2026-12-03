package com.rider.dispatchservice.events;

import org.slf4j.MDC;
import com.railcab.resilient.TenantIdPropagation;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.dispatchservice.dispatch.dto.SearchDispatchRequest;
import com.rider.dispatchservice.dispatch.service.DispatchService;
import com.rider.dispatchservice.dispatch.service.RideCityResolver;
import com.rider.dispatchservice.shared.VehicleTypeCodes;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Starts the dispatch search for each ride-created event (topic {@code ride-created}), once per event id. The event's
 * organization stamps the search; its city code picks the city's dispatch settings, and when the event carries none
 * the city is found from the pickup point ({@link RideCityResolver}).
 */
@Component
@RequiredArgsConstructor
public class RideCreatedEventConsumer {
    private final DispatchService dispatchService;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbc;
    private final RideCityResolver rideCityResolver;

    @Transactional
    @KafkaListener(topics = EventConstants.RIDE_CREATED_TOPIC, groupId = "${spring.kafka.consumer.group-id:dispatch-ride-created-group}")
    public void onRideCreated(String message) throws Exception {
        var json = objectMapper.readTree(message);
        String rideId = json.path("rideId").asText();
        if (rideId.isBlank()) throw new IllegalArgumentException("rideId is required");
        String eventId = json.path("eventId").asText(EventConstants.LEGACY_RIDE_CREATED_EVENT_PREFIX + rideId);
        // The reservation and dispatch writes roll back together. A replay after commit is a no-op.
        if (jdbc.update("INSERT INTO integration_inbox(event_id) VALUES (?) ON CONFLICT DO NOTHING", eventId) == 0) return;
        var request = new SearchDispatchRequest();
        if (json.hasNonNull("pickupLat")) request.setPickupLat(json.get("pickupLat").asDouble());
        if (json.hasNonNull("pickupLng")) request.setPickupLng(json.get("pickupLng").asDouble());
        if (json.hasNonNull("radiusKm")) request.setRadiusKm(json.get("radiusKm").asDouble());
        request.setVehicleType(VehicleTypeCodes.normalize(json.path("vehicleType").asText()));
        String tenantId = json.path("tenantId").asText(null);
        request.setTenantId(tenantId == null || tenantId.isBlank() ? null : tenantId.trim());
        // The organization is passed explicitly: this thread has no request organization of its own.
        request.setCityCode(rideCityResolver.resolve(json.path("cityCode").asText(null),
                request.getPickupLat(), request.getPickupLng(), request.getTenantId()));
        // Calls this handler makes to sibling services carry the ride organization (TenantIdPropagation).
        if (request.getTenantId() != null) MDC.put(TenantIdPropagation.MDC_KEY, request.getTenantId());
        try {
            dispatchService.searchAndOffer(rideId, request);
        } finally {
            MDC.remove(TenantIdPropagation.MDC_KEY);
        }
    }
}
