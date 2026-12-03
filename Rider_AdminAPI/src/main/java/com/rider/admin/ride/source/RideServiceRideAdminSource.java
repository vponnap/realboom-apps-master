package com.rider.admin.ride.source;



import com.rider.admin.shared.money.Money;
import com.rider.admin.integration.ride.RideServiceClient;
import com.rider.admin.ride.dto.BookingRideView;
import com.rider.admin.shared.dto.PageResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * Postgres mode: rides are owned by Rider_RideService, so every read and admin action goes through
 * its /api/v1/internal/admin/rides API (service-token authenticated). Status guards (e.g. fare can
 * only be overridden on completed rides) are enforced by RideService and surface as 409s.
 */
@Component
@ConditionalOnProperty(prefix = "rider.admin.persistence", name = "type", havingValue = "postgres")
public class RideServiceRideAdminSource implements RideAdminSource {

    private final RideServiceClient client;

    public RideServiceRideAdminSource(RideServiceClient client) {
        this.client = client;
    }

    @Override
    public PageResponse<BookingRideView> findAll(String driverId, String userId, String status,
                                                 String vehicleType, Instant from, Instant to,
                                                 int page, int size) {
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("driverId", driverId);
        parameters.put("customerId", userId);
        parameters.put("status", status);
        parameters.put("vehicleType", vehicleType);
        parameters.put("from", from);
        parameters.put("to", to);
        parameters.put("page", page);
        parameters.put("size", size);
        return client.findAll(parameters);
    }

    @Override
    public BookingRideView findById(String id) {
        return client.findById(id);
    }

    @Override
    public BookingRideView overrideFare(String id, Money newFare, String reason, String adminUserId) {
        return client.overrideFare(id, newFare, reason, adminUserId);
    }

    @Override
    public BookingRideView overrideCancellationFee(String id, Money fee, String reason, String adminUserId) {
        return client.overrideCancellationFee(id, fee, reason, adminUserId);
    }

    @Override
    public BookingRideView forceComplete(String id, String reason, Money overrideFare, String adminUserId) {
        return client.forceComplete(id, overrideFare, reason, adminUserId);
    }

    @Override
    public BookingRideView reassign(String id, String newDriverId, String reason, String adminUserId) {
        return client.reassign(id, newDriverId, reason, adminUserId);
    }

    @Override
    public BookingRideView cancel(String id, String reason, String adminUserId) {
        return client.cancel(id, reason, adminUserId);
    }
}
