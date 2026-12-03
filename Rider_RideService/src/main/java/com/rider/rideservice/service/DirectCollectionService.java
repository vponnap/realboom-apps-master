package com.rider.rideservice.service;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.DispatchServiceClient;
import com.rider.rideservice.client.dto.DriverSummary;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.CashCollectionChannel;
import com.rider.rideservice.model.DirectCollection;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.security.AuthPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Cash and UPI rides are paid to the driver directly (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md, D12-D13). This service:
 * <ul>
 *   <li>confirms the driver's collection ({@link RideService#confirmCash}, its own transaction) and then fixes the ride's fare split
 *       straight away, outside that transaction, so the sale reaches the ledger on the next posting run instead of waiting for the
 *       background split job (a ride without a split is never posted, and the job only looks back a limited window). When no plan
 *       is in force yet the split job keeps trying, as for any other ride;</li>
 *   <li>adds the driver's UPI id to the driver summary for the ride's own customer while a direct-collection ride awaits payment,
 *       so the customer app can show the {@code upi://pay} link and the QR.</li>
 * </ul>
 * The Payment record of the collection is written by {@link DirectCollectionRecorder} in the background.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DirectCollectionService {

    private final RideService rides;
    private final RideSplitService splits;
    private final DispatchServiceClient dispatch;

    /**
     * The assigned driver confirms the fare was collected in cash or by UPI to their own UPI id.
     *
     * @throws org.springframework.security.access.AccessDeniedException caller is not the assigned driver (403)
     * @throws com.rider.rideservice.shared.exception.RideConflictException not a cash or UPI ride, or not awaiting payment (409)
     */
    public RideRequestEntity confirm(String rideId, AuthPrincipal principal, CashCollectionChannel channel) {
        RideRequestEntity ride = rides.confirmCash(rideId, principal, channel);
        fixSplitQuietly(ride);
        return ride;
    }

    /** Never fails the confirmation: the collection is already recorded, and the split job fills in what is missing. */
    private void fixSplitQuietly(RideRequestEntity ride) {
        if (ride.getDriverShare() != null) {
            return;
        }
        try {
            splits.splitOf(ride);
        } catch (DownstreamUnavailableException e) {
            log.warn("Fare split of ride {} not fixed at confirmation (franchise service unavailable); the split job retries",
                    ride.getId());
        } catch (RuntimeException e) {
            log.info("Fare split of ride {} not fixed at confirmation ({}); the split job retries", ride.getId(), e.getMessage());
        }
    }

    /**
     * The driver summary as {@code caller} may see it: with the driver's UPI id only for the ride's own customer, only while a cash
     * or UPI ride is in PAYMENT_PENDING. Otherwise (and when Dispatch cannot answer) the summary is returned unchanged.
     */
    public DriverSummary forCaller(RideRequestEntity ride, DriverSummary summary, AuthPrincipal caller) {
        if (summary == null || !mayShowUpiId(ride, caller)) {
            return summary;
        }
        try {
            return dispatch.getDriverUpiId(ride.getDriverId(), ride.getTenantId()).map(summary::withUpiId).orElse(summary);
        } catch (RuntimeException e) {
            log.warn("Driver UPI id of ride {} unavailable ({}); returning the summary without it", ride.getId(), e.getMessage());
            return summary;
        }
    }

    /** The ride's customer, a cash or UPI ride, awaiting payment, with an assigned driver. */
    static boolean mayShowUpiId(RideRequestEntity ride, AuthPrincipal caller) {
        return caller != null && caller.userId() != null && caller.userId().equals(ride.getCustomerId())
                && !caller.isDriver()
                && ride.getDriverId() != null
                && ride.getStatus() == RideStatus.PAYMENT_PENDING
                && DirectCollection.isDirect(ride.getPaymentMethod());
    }
}
