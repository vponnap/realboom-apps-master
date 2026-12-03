package com.rider.rideservice.repository.jpa;

import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** Spring Data JPA binding for {@code ride_requests}. Not injected directly — see {@link RideRequestRepositoryImpl}. */
interface JpaRideRequestRepository extends JpaRepository<RideRequestEntity, String>, JpaSpecificationExecutor<RideRequestEntity> {

    Page<RideRequestEntity> findByCustomerId(String customerId, Pageable pageable);

    Page<RideRequestEntity> findByDriverId(String driverId, Pageable pageable);

    Page<RideRequestEntity> findByCustomerIdAndDriverId(String customerId, String driverId, Pageable pageable);

    List<RideRequestEntity> findByCustomerIdAndStatusIn(String customerId, List<RideStatus> statuses);

    List<RideRequestEntity> findByStatusAndScheduledAtBefore(RideStatus status, LocalDateTime before);

    Optional<RideRequestEntity> findFirstByCustomerIdAndStatusNotInOrderByCreatedAtDesc(
            String customerId, List<RideStatus> excludedStatuses);

    boolean existsByCustomerIdAndStatusIn(String customerId, List<RideStatus> statuses);

    boolean existsByDriverIdAndStatusInAndIdNot(String driverId, List<RideStatus> statuses, String id);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update RideRequestEntity r set r.status = :next, r.version = coalesce(r.version, 0) + 1 "
            + "where r.id = :id and r.status = :expected")
    int transitionStatusIfCurrent(@Param("id") String id, @Param("expected") RideStatus expected,
                                  @Param("next") RideStatus next);

    /**
     * Status and payment method are literals on purpose: the partial index idx_ride_requests_wallet_settlement is only
     * usable when the query repeats its condition, and bound parameters cannot match it under a generic plan.
     */
    @Query("select r from RideRequestEntity r where r.status = com.rider.rideservice.model.RideStatus.PAYMENT_PENDING "
            + "and lower(r.paymentMethod) = 'wallet' "
            + "and (r.createdAt >= :since or r.disputeResolvedAt >= :resolvedSince) "
            + "and (r.nextSettlementAt is null or r.nextSettlementAt <= :now) "
            + "and (r.disputeStatus is null or r.disputeStatus <> com.rider.rideservice.model.DisputeStatus.OPEN) "
            + "order by r.createdAt asc, r.id asc")
    List<RideRequestEntity> findWalletRidesDueForSettlement(@Param("since") LocalDateTime since,
                                                            @Param("resolvedSince") java.time.Instant resolvedSince,
                                                            @Param("now") LocalDateTime now, Pageable pageable);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    // The split is recorded in the currency of the fare it splits (a split is only fixed for a ride with a fare, V20).
    @Query("update RideRequestEntity r set r.platformFee = :fee, r.driverShare = :share, r.feePlanId = :planId, "
            + "r.feePlanVersion = :planVersion, r.feeFixedAt = :at, "
            + "r.platformFeeCurrency = coalesce(r.finalFareCurrency, r.estimatedFareCurrency), "
            + "r.driverShareCurrency = coalesce(r.finalFareCurrency, r.estimatedFareCurrency) "
            + "where r.id = :id and r.driverShare is null")
    int fixSplit(@Param("id") String id, @Param("fee") java.math.BigDecimal fee, @Param("share") java.math.BigDecimal share,
                 @Param("planId") String planId, @Param("planVersion") Integer planVersion, @Param("at") LocalDateTime at);

    /** Statuses are literals so the partial index idx_ride_requests_split_missing (V16) is usable. */
    @Query("select r from RideRequestEntity r where r.driverShare is null and r.status in ("
            + "com.rider.rideservice.model.RideStatus.PAYMENT_PENDING, com.rider.rideservice.model.RideStatus.PAYMENT_COMPLETED, "
            + "com.rider.rideservice.model.RideStatus.CLOSED) and r.createdAt >= :since "
            + "and (r.finalFare is not null or r.estimatedFare is not null) order by r.createdAt asc, r.id asc")
    List<RideRequestEntity> findCompletedWithoutSplit(@Param("since") LocalDateTime since, Pageable pageable);

    /** The condition repeats the partial index idx_ride_requests_sale_unposted (V17) so it is usable. */
    @Query("select r from RideRequestEntity r where r.salePostedAt is null and r.driverShare is not null "
            + "and r.operatorType is not null and r.createdAt >= :since "
            + "and (r.nextSalePostAt is null or r.nextSalePostAt <= :now) order by r.createdAt asc, r.id asc")
    List<RideRequestEntity> findSalesDueForLedger(@Param("since") LocalDateTime since, @Param("now") LocalDateTime now,
                                                  Pageable pageable);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update RideRequestEntity r set r.salePostedAt = :at where r.id = :id and r.salePostedAt is null")
    int markSalePosted(@Param("id") String id, @Param("at") LocalDateTime at);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update RideRequestEntity r set r.salePostAttempts = coalesce(r.salePostAttempts, 0) + 1, "
            + "r.nextSalePostAt = :nextAt where r.id = :id")
    int deferSalePost(@Param("id") String id, @Param("nextAt") LocalDateTime nextAt);

    /** The condition repeats the partial index idx_ride_requests_collection_unrecorded (V21) so it is usable. */
    @Query("select r from RideRequestEntity r where r.collectionChannel is not null and r.collectionRecordedAt is null "
            + "and r.paymentStatus = com.rider.rideservice.model.PaymentStatus.COMPLETED and r.createdAt >= :since "
            + "and (r.nextCollectionRecordAt is null or r.nextCollectionRecordAt <= :now) order by r.createdAt asc, r.id asc")
    List<RideRequestEntity> findCollectionsDueForPayment(@Param("since") LocalDateTime since, @Param("now") LocalDateTime now,
                                                         Pageable pageable);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update RideRequestEntity r set r.collectionRecordedAt = :at where r.id = :id and r.collectionRecordedAt is null")
    int markCollectionRecorded(@Param("id") String id, @Param("at") LocalDateTime at);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update RideRequestEntity r set r.collectionRecordAttempts = coalesce(r.collectionRecordAttempts, 0) + 1, "
            + "r.nextCollectionRecordAt = :nextAt where r.id = :id")
    int deferCollectionRecord(@Param("id") String id, @Param("nextAt") LocalDateTime nextAt);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update RideRequestEntity r set r.settlementAttempts = coalesce(r.settlementAttempts, 0) + 1, "
            + "r.nextSettlementAt = :nextAt where r.id = :id")
    int deferSettlement(@Param("id") String id, @Param("nextAt") LocalDateTime nextAt);

    /** Status is a literal so the partial index idx_ride_requests_searching_started (V19) is usable. */
    @Query("select r from RideRequestEntity r where r.status = com.rider.rideservice.model.RideStatus.SEARCHING "
            + "and coalesce(r.searchStartedAt, r.createdAt) < :before "
            + "order by coalesce(r.searchStartedAt, r.createdAt) asc, r.id asc")
    List<RideRequestEntity> findSearchesStartedBefore(@Param("before") LocalDateTime before, Pageable pageable);

    /** Status is a literal so the partial index idx_ride_requests_early_drop_due (V13) is usable. */
    @Query("select r from RideRequestEntity r where r.status = com.rider.rideservice.model.RideStatus.EARLY_DROP_REQUESTED "
            + "and r.earlyDropExpiresAt <= :now order by r.earlyDropExpiresAt asc, r.id asc")
    List<RideRequestEntity> findEarlyDropsDue(@Param("now") java.time.Instant now, Pageable pageable);

    /**
     * Claims the ride's one DRIVER_NEARBY notification while the driver is still on the way. No version bump: the
     * entity is {@code @DynamicUpdate}, so a concurrent lifecycle save neither fails nor writes the marker back.
     */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update RideRequestEntity r set r.driverNearbyNotifiedAt = :now where r.id = :id "
            + "and r.driverNearbyNotifiedAt is null and r.status in ("
            + "com.rider.rideservice.model.RideStatus.DRIVER_ASSIGNED, com.rider.rideservice.model.RideStatus.DRIVER_ACCEPTED, "
            + "com.rider.rideservice.model.RideStatus.DRIVER_ARRIVING)")
    int claimDriverNearbyNotice(@Param("id") String id, @Param("now") java.time.Instant now);

    /** Claims the ride's one WAITING_CHARGE_STARTED notification while it is still waiting at pickup. */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update RideRequestEntity r set r.waitingChargeStartedNotifiedAt = :now where r.id = :id "
            + "and r.waitingChargeStartedNotifiedAt is null "
            + "and r.status = com.rider.rideservice.model.RideStatus.DRIVER_AT_PICKUP")
    int claimWaitingChargeNotice(@Param("id") String id, @Param("now") java.time.Instant now);

    /** Claims the one confirmation call of a pending early drop. */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update RideRequestEntity r set r.earlyDropVoiceCallAt = :now where r.id = :id "
            + "and r.earlyDropVoiceCallAt is null "
            + "and r.status = com.rider.rideservice.model.RideStatus.EARLY_DROP_REQUESTED")
    int claimEarlyDropVoiceCall(@Param("id") String id, @Param("now") java.time.Instant now);

    /** Literal conditions so the partial index idx_ride_requests_waiting_due (V18) is usable. */
    @Query("select r from RideRequestEntity r where r.status = com.rider.rideservice.model.RideStatus.DRIVER_AT_PICKUP "
            + "and r.waitingChargeStartedNotifiedAt is null and r.arrivedAtPickupAt is not null "
            + "order by r.arrivedAtPickupAt asc, r.id asc")
    List<RideRequestEntity> findWaitingForChargeNotice(Pageable pageable);

    /** Literal conditions so the partial index idx_ride_requests_early_drop_call_due (V18) is usable. */
    @Query("select r from RideRequestEntity r where r.status = com.rider.rideservice.model.RideStatus.EARLY_DROP_REQUESTED "
            + "and r.earlyDropVoiceCallAt is null and r.earlyDropRequestedAt is not null "
            + "order by r.earlyDropRequestedAt asc, r.id asc")
    List<RideRequestEntity> findEarlyDropsAwaitingCall(Pageable pageable);

    @Query("select r from RideRequestEntity r where r.status = com.rider.rideservice.model.RideStatus.SCHEDULED "
            + "and r.scheduledAt <= :cutoff and r.scheduledReminderSentAt is null")
    List<RideRequestEntity> findScheduledDueForReminder(@Param("cutoff") LocalDateTime cutoff);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update RideRequestEntity r set r.scheduledReminderSentAt = :sentAt, r.version = coalesce(r.version, 0) + 1 "
            + "where r.id = :id and r.status = com.rider.rideservice.model.RideStatus.SCHEDULED "
            + "and r.scheduledReminderSentAt is null")
    int claimScheduledReminder(@Param("id") String id, @Param("sentAt") LocalDateTime sentAt);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update RideRequestEntity r set r.otpFailedAttempts = coalesce(r.otpFailedAttempts, 0) + 1, "
            + "r.otpLockedUntil = case when coalesce(r.otpFailedAttempts, 0) + 1 >= :max then :lockUntil "
            + "else r.otpLockedUntil end where r.id = :id")
    int recordFailedOtpAttempt(@Param("id") String id, @Param("max") int max,
                               @Param("lockUntil") LocalDateTime lockUntil);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update RideRequestEntity r set r.otpFailedAttempts = 0, r.otpLockedUntil = null where r.id = :id")
    int resetOtpAttempts(@Param("id") String id);
}
