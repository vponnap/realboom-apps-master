package com.rider.admin.ride.source;



import com.rider.admin.shared.money.Money;
import com.rider.admin.ride.dto.BookingRideView;
import com.rider.admin.shared.dto.PageResponse;

import java.time.Instant;

/**
 * Where the admin ride screens read and change rides. Chosen by rider.admin.persistence.type:
 * {@code mongo} -> {@link MongoRideAdminSource} (legacy bookings collections),
 * {@code postgres} -> {@link RideServiceRideAdminSource} (Rider_RideService internal admin API).
 */
public interface RideAdminSource {

    PageResponse<BookingRideView> findAll(String driverId, String userId, String status,
                                          String vehicleType, Instant from, Instant to,
                                          int page, int size);

    BookingRideView findById(String id);

    BookingRideView overrideFare(String id, Money newFare, String reason, String adminUserId);

    BookingRideView overrideCancellationFee(String id, Money fee, String reason, String adminUserId);

    BookingRideView forceComplete(String id, String reason, Money overrideFare, String adminUserId);

    BookingRideView reassign(String id, String newDriverId, String reason, String adminUserId);

    BookingRideView cancel(String id, String reason, String adminUserId);
}
