package com.rider.admin.analytics.service;

import com.rider.admin.integration.ride.RideServiceClient;
import com.rider.admin.integration.ride.RideStatusCount;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import static com.rider.admin.analytics.AnalyticsConstants.CANCELLED_BY_CUSTOMER;
import static com.rider.admin.analytics.AnalyticsConstants.CANCELLED_BY_DRIVER;
import static com.rider.admin.analytics.AnalyticsConstants.UI_CANCELLED;
import static com.rider.admin.analytics.AnalyticsConstants.UI_COMPLETED;
import static com.rider.admin.analytics.AnalyticsConstants.UI_IN_PROGRESS;
import static com.rider.admin.analytics.AnalyticsConstants.UI_PENDING;
import static com.rider.admin.analytics.AnalyticsConstants.UI_SCHEDULED;

/**
 * The ride counts the dashboard shows, built from RideService's status/cancelledBy aggregate. Every ride status is
 * mapped to the admin UI status with {@link RideServiceClient#toUiStatus} exactly as the old per-ride code did, so the
 * totals equal what counting the full ride list in memory produced.
 *
 * @param total               all rides
 * @param completed           UI status COMPLETED
 * @param cancelled           UI status CANCELLED
 * @param cancelledByCustomer cancelled, cancelledBy CUSTOMER (any case)
 * @param cancelledByDriver   cancelled, cancelledBy DRIVER (any case)
 * @param inProgress          UI status IN_PROGRESS (the dashboard's live rides)
 * @param open                UI status PENDING, IN_PROGRESS or SCHEDULED (the breakdown's "In Progress" segment)
 */
public record RideStatusTally(long total, long completed, long cancelled, long cancelledByCustomer,
                              long cancelledByDriver, long inProgress, long open) {

    private static final Set<String> OPEN_STATUSES = Set.of(UI_PENDING, UI_IN_PROGRESS, UI_SCHEDULED);

    /** Sums the aggregate groups into the dashboard's counts. */
    public static RideStatusTally of(List<RideStatusCount> counts) {
        long total = 0, completed = 0, cancelled = 0, byCustomer = 0, byDriver = 0, inProgress = 0, open = 0;
        for (RideStatusCount group : counts) {
            long n = group.count();
            String ui = RideServiceClient.toUiStatus(group.status()).toUpperCase(Locale.ROOT);
            total += n;
            if (UI_COMPLETED.equals(ui)) completed += n;
            if (UI_CANCELLED.equals(ui)) {
                cancelled += n;
                if (CANCELLED_BY_CUSTOMER.equalsIgnoreCase(group.cancelledBy())) byCustomer += n;
                if (CANCELLED_BY_DRIVER.equalsIgnoreCase(group.cancelledBy())) byDriver += n;
            }
            if (UI_IN_PROGRESS.equals(ui)) inProgress += n;
            if (OPEN_STATUSES.contains(ui)) open += n;
        }
        return new RideStatusTally(total, completed, cancelled, byCustomer, byDriver, inProgress, open);
    }
}
