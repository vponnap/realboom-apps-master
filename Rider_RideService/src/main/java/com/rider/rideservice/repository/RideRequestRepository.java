package com.rider.rideservice.repository;

import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Persistence port for the {@code ride_requests} table — the ride source-of-truth.
 * Database-agnostic by design: implementations (e.g. {@code jpa.RideRequestRepositoryImpl})
 * own the storage-specific details, so callers can swap the backing store without touching
 * the service layer.
 */
public interface RideRequestRepository {

    RideRequestEntity save(RideRequestEntity ride);

    Optional<RideRequestEntity> findById(String rideId);

    /**
     * The ride by id whatever the current caller's organization. Only for a caller that proves its right to the ride
     * another way and checks the ride's organization itself (the public trip-tracking read: share token, link tenant).
     */
    Optional<RideRequestEntity> findByIdIgnoringTenant(String rideId);

    Page<RideRequestEntity> findByCustomerId(String customerId, Pageable pageable);

    Page<RideRequestEntity> findByDriverId(String driverId, Pageable pageable);

    Page<RideRequestEntity> findByCustomerIdAndDriverId(String customerId, String driverId, Pageable pageable);

    List<RideRequestEntity> findByCustomerIdAndStatusIn(String customerId, List<RideStatus> statuses);

    List<RideRequestEntity> findByStatusAndScheduledAtBefore(RideStatus status, LocalDateTime before);

    /**
     * Oldest first, at most {@code limit}: rides still SEARCHING whose search started before {@code before} (the
     * search start, or the creation time for a ride from before the search start was stored).
     */
    List<RideRequestEntity> findSearchesStartedBefore(LocalDateTime before, int limit);

    /**
     * Oldest first, at most {@code limit}: wallet rides awaiting payment, created since {@code since} or whose dispute
     * was resolved since {@code resolvedSince} (a dispute can take ops longer than the settlement window), that are not
     * backing off after a failed settlement at {@code now} and have no OPEN dispute (ops resolve it first).
     */
    List<RideRequestEntity> findWalletRidesDueForSettlement(LocalDateTime since, java.time.Instant resolvedSince,
                                                            LocalDateTime now, int limit);

    /**
     * Oldest first, at most {@code limit}: rides still waiting for the customer's early-drop answer whose answer time
     * ({@code earlyDropExpiresAt}) is at or before {@code now}.
     */
    List<RideRequestEntity> findEarlyDropsDue(java.time.Instant now, int limit);

    /**
     * Claims the ride's one DRIVER_NEARBY notification (marker null -> {@code now}) while it is DRIVER_ASSIGNED,
     * DRIVER_ACCEPTED or DRIVER_ARRIVING.
     *
     * @return 1 when this caller won the claim, 0 when it was already sent or the ride moved on
     */
    int claimDriverNearbyNotice(String rideId, java.time.Instant now);

    /** As {@link #claimDriverNearbyNotice} for WAITING_CHARGE_STARTED, while the ride is DRIVER_AT_PICKUP. */
    int claimWaitingChargeNotice(String rideId, java.time.Instant now);

    /** As {@link #claimDriverNearbyNotice} for the early-drop confirmation call, while EARLY_DROP_REQUESTED. */
    int claimEarlyDropVoiceCall(String rideId, java.time.Instant now);

    /** Oldest arrival first, at most {@code limit}: rides waiting at pickup whose waiting-charge notice is not sent. */
    List<RideRequestEntity> findWaitingForChargeNotice(int limit);

    /** Oldest request first, at most {@code limit}: early drops still waiting for an answer that were not called. */
    List<RideRequestEntity> findEarlyDropsAwaitingCall(int limit);

    /**
     * The caller's organization's rides with a dispute, newest dispute first (id as tie-break).
     *
     * @param status the dispute status to list, null for every ride that has (or had) a dispute
     */
    Page<RideRequestEntity> findDisputes(com.rider.rideservice.model.DisputeStatus status, Pageable pageable);

    /**
     * Stores how the ride's fare divides, once: only when no split is stored yet (a second writer changes nothing).
     *
     * @return 1 when stored, 0 when the ride already had one
     */
    int fixSplit(String rideId, java.math.BigDecimal platformFee, java.math.BigDecimal driverShare, String planId, Integer planVersion,
                 LocalDateTime at);

    /** Oldest first, at most {@code limit}: finished rides created since {@code since} that have a fare but no split yet. */
    List<RideRequestEntity> findCompletedWithoutSplit(LocalDateTime since, int limit);

    /**
     * Oldest first, at most {@code limit}: rides created since {@code since} with an operator and a fixed split whose sale is not
     * booked to the commission ledger yet, and that are not backing off at {@code now}. Every organization (a background job).
     */
    List<RideRequestEntity> findSalesDueForLedger(LocalDateTime since, LocalDateTime now, int limit);

    /** Records that the ride's sale was booked; 0 when it already was. */
    int markSalePosted(String rideId, LocalDateTime at);

    /** Counts a failed booking and leaves the ride out of {@link #findSalesDueForLedger} until {@code nextAt}. */
    int deferSalePost(String rideId, LocalDateTime nextAt);

    /**
     * Oldest first, at most {@code limit}: paid rides created since {@code since} whose direct collection (cash or UPI to the
     * driver) is not recorded in Rider_PaymentService yet, and that are not backing off at {@code now}. Every organization (a
     * background job).
     */
    List<RideRequestEntity> findCollectionsDueForPayment(LocalDateTime since, LocalDateTime now, int limit);

    /** Records that the ride's direct collection was recorded as a payment; 0 when it already was. */
    int markCollectionRecorded(String rideId, LocalDateTime at);

    /** Counts a failed recording and leaves the ride out of {@link #findCollectionsDueForPayment} until {@code nextAt}. */
    int deferCollectionRecord(String rideId, LocalDateTime nextAt);

    /** Counts a failed settlement and leaves the ride out of {@link #findWalletRidesDueForSettlement} until {@code nextAt}. */
    int deferSettlement(String rideId, LocalDateTime nextAt);

    /**
     * Backs {@code GET /rides/active} (RideService#findActiveRide) — used by
     * Rider_CustomerService's account-deletion safety guard to check whether a customer has
     * a ride still in flight, without fetching and filtering the customer's whole ride
     * history in Java. "Active" = any status not in the excluded (terminal) list.
     */
    Optional<RideRequestEntity> findFirstByCustomerIdAndStatusNotInOrderByCreatedAtDesc(
            String customerId, List<RideStatus> excludedStatuses);

    /** True when the customer already has a ride in any of {@code statuses}. */
    boolean existsByCustomerIdAndStatusIn(String customerId, List<RideStatus> statuses);

    /** True when the driver is assigned to a ride other than {@code excludedRideId} in any of {@code statuses}. */
    boolean existsByDriverIdAndStatusInAndIdNot(String driverId, List<RideStatus> statuses, String excludedRideId);

    /**
     * Atomically moves the ride to {@code next} only if it is currently {@code expected}.
     * @return 1 if this caller won the transition, 0 if the ride was not in {@code expected}
     *         (already activated, cancelled or rescheduled by someone else).
     */
    int transitionStatusIfCurrent(String rideId, RideStatus expected, RideStatus next);

    /** SCHEDULED rides due within the reminder window whose reminder has not been queued yet. */
    List<RideRequestEntity> findScheduledDueForReminder(LocalDateTime cutoff);

    /**
     * Atomically stamps the reminder as sent for a still-SCHEDULED ride.
     * @return 1 if this caller claimed the reminder, 0 if it was already sent or the ride moved on.
     */
    int claimScheduledReminder(String rideId, LocalDateTime sentAt);

    /**
     * Atomically increments the wrong-OTP counter and, once it reaches {@code maxAttempts},
     * sets the lockout to {@code lockUntil}. The caller's transaction must not roll back when it
     * then rejects the request, or the count is lost (see {@code RideService#startRide}).
     */
    int recordFailedOtpAttempt(String rideId, int maxAttempts, LocalDateTime lockUntil);

    /** Clears the wrong-OTP counter and lockout (used once a lockout has expired). */
    int resetOtpAttempts(String rideId);
}
