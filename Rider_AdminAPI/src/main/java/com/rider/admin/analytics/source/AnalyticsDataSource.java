package com.rider.admin.analytics.source;


import com.rider.admin.shared.money.Money;
import org.bson.Document;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Raw inputs for the admin analytics / dashboard screens; AnalyticsService does the aggregation.
 * Chosen by rider.admin.persistence.type: {@code mongo} -> {@link MongoAnalyticsDataSource}
 * (legacy bookings + admin collections), {@code postgres} -> {@link ServiceAnalyticsDataSource}
 * (RideService, DispatchService, CustomerService ratings, UAM).
 */
public interface AnalyticsDataSource {

    /**
     * Rides created in [from, to] (null = open-ended), normalised to one shape:
     * {@code id, status} (PENDING | SCHEDULED | DRIVER_ASSIGNED | STARTED | COMPLETED | CANCELLED),
     * {@code cancelledBy} (USER | DRIVER | ADMIN | SYSTEM), {@code totalAmount, fareAmount,
     * createdAt} (Instant), {@code pickupLocation, pickupLat, pickupLng, surgeMultiplier, driverId, userId}.
     */
    List<Document> rides(Instant from, Instant to);

    /** Driver head-counts; {@code createdBetween} counts drivers created in [createdFrom, createdTo]. */
    DriverCounts driverCounts(Instant createdFrom, Instant createdTo);

    /** Top drivers by accepted rides: rows {name, city, total_rides, total_requests, avg_rating, feedback_count, acceptance_rate}. */
    List<Map<String, Object>> driverLeaderboard(int limit);

    CustomerMetrics customerMetrics();

    record DriverCounts(long total, long active, long pendingApproval, long documentsRejected,
                        long createdBetween, Map<String, Long> byStatus) { }

    /** trend rows: {period (MMM), new, returning} for the last 6 months, oldest first. */
    record CustomerMetrics(long total, long active, long withRides, long returning, Money avgLtv,
                           List<Map<String, Object>> trend) { }
}
