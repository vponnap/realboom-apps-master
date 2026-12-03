package com.railcab.train.booking.repository;

import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.persistence.TenantClauses;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data repository behind {@link TrainBookingJpaAdapter}. Not meant to be used directly: status
 * parameters must already be upper-case (the adapter normalises them) and the status columns are
 * compared with {@code upper(...)}.
 */
public interface TrainBookingJpaRepository extends JpaRepository<TrainBooking, Long>, JpaSpecificationExecutor<TrainBooking> {

    /** Finds by external reference. */
    Optional<TrainBooking> findByClientTxnId(String clientTxnId);

    /** Finds by external reference and owner. */
    Optional<TrainBooking> findByClientTxnIdAndUserId(String clientTxnId, String userId);

    /** Existence check on the external reference. */
    boolean existsByClientTxnId(String clientTxnId);

    /** Newest booking carrying the PNR. */
    Optional<TrainBooking> findFirstByPnrOrderByIdDesc(String pnr);

    /** Finds by Razorpay order id. */
    Optional<TrainBooking> findByRazorpayOrderId(String razorpayOrderId);

    /** Finds by Razorpay payment id. */
    Optional<TrainBooking> findByRazorpayPaymentId(String razorpayPaymentId);

    /** Finds by refund reference. */
    Optional<TrainBooking> findByRefundReference(String refundReference);

    /** A user's bookings, newest first. */
    @Query(value = "select t from TrainBooking t where t.userId = :userId and " + TenantClauses.T
            + " order by t.createdAt desc, t.id desc",
            countQuery = "select count(t) from TrainBooking t where t.userId = :userId and " + TenantClauses.T)
    Page<TrainBooking> findByUserIdOrderByCreatedAtDesc(@Param("userId") String userId, Pageable pageable);

    /** Counts bookings of a payment status updated since a time. */
    @Query("select count(t) from TrainBooking t where upper(t.localPaymentStatus) = :status and t.updatedAt >= :from and " + TenantClauses.T)
    long countByPaymentStatusUpdatedSince(@Param("status") String status, @Param("from") OffsetDateTime from);

    /** One-shot, race-free consumption of the callback nonce. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update TrainBooking t set t.callbackConsumedAt = :now, t.updatedAt = :now, t.version = t.version + 1 "
            + "where t.clientTxnId = :clientTxnId and t.callbackNonce = :nonce and t.callbackConsumedAt is null")
    int consumeCallbackNonce(@Param("clientTxnId") String clientTxnId, @Param("nonce") String nonce,
                             @Param("now") OffsetDateTime now);

    /** Per-status counts. */
    @Query("select new com.railcab.train.booking.repository.TrainBookingStatusCountRow(t.irctcBookingStatus, count(t.id)) "
            + "from TrainBooking t where " + TenantClauses.T + " group by t.irctcBookingStatus")
    List<TrainBookingStatusCountRow> countByIrctcStatus();

    /** Dashboard "today" aggregates. */
    @Query("select new com.railcab.train.booking.repository.TrainDashboardTodayStats("
            + "count(t.id), coalesce(sum(t.totalAmount), 0bd), "
            + "count(case when upper(t.irctcBookingStatus) in " + BookingStatusGroups.CONFIRMED + " then t.id end), "
            + "count(case when upper(t.irctcBookingStatus) in " + BookingStatusGroups.FAILED + " then t.id end), "
            + "count(case when upper(t.irctcBookingStatus) not in " + BookingStatusGroups.SETTLED + " then t.id end)) "
            + "from TrainBooking t where t.createdAt >= :from and " + TenantClauses.T)
    TrainDashboardTodayStats findTodayStats(@Param("from") OffsetDateTime from);

    /** Dashboard "yesterday" aggregates. */
    @Query("select new com.railcab.train.booking.repository.TrainDashboardYesterdayStats("
            + "count(t.id), coalesce(sum(t.totalAmount), 0bd), "
            + "count(case when upper(t.irctcBookingStatus) in " + BookingStatusGroups.CONFIRMED + " then t.id end)) "
            + "from TrainBooking t where t.createdAt >= :from and t.createdAt < :to and " + TenantClauses.T)
    TrainDashboardYesterdayStats findYesterdayStats(@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    /** Distinct booking users since a time. */
    @Query("select count(distinct t.userId) from TrainBooking t where t.createdAt >= :from and " + TenantClauses.T)
    long countDistinctUsersSince(@Param("from") OffsetDateTime from);

    /** Distinct booking users in a window. */
    @Query("select count(distinct t.userId) from TrainBooking t where t.createdAt >= :from and t.createdAt < :to and " + TenantClauses.T)
    long countDistinctUsersBetween(@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    /** Trend source rows. */
    @Query("select new com.railcab.train.booking.repository.TrainBookingTrendRow(t.createdAt, t.totalAmount) "
            + "from TrainBooking t where t.createdAt >= :from and " + TenantClauses.T)
    List<TrainBookingTrendRow> findTrendSince(@Param("from") OffsetDateTime from);

    /** TDR report summary. */
    @Query("select new com.railcab.train.booking.repository.TdrSummaryStats("
            + "count(t.id), count(case when upper(t.localPaymentStatus) = 'REFUNDED' then t.id end), "
            + "count(case when upper(t.localPaymentStatus) <> 'REFUNDED' then t.id end), "
            + "coalesce(sum(t.totalAmount), 0bd)) "
            + "from TrainBooking t where upper(t.irctcBookingStatus) in " + BookingStatusGroups.CANCELLED
            + " and t.createdAt >= :from and t.createdAt <= :to and " + TenantClauses.T)
    TdrSummaryStats findTdrSummaryBetween(@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    /** TDR report time series rows. */
    @Query("select new com.railcab.train.booking.repository.TdrTimeRow(t.createdAt, t.localPaymentStatus) "
            + "from TrainBooking t where upper(t.irctcBookingStatus) in " + BookingStatusGroups.CANCELLED
            + " and t.createdAt >= :from and t.createdAt <= :to and " + TenantClauses.T)
    List<TdrTimeRow> findTdrTimeSeriesBetween(@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    /** Cancelled bookings by class. */
    @Query("select new com.railcab.train.booking.repository.TrainClassStatsRow(t.jClass, count(t.id), coalesce(sum(t.totalAmount), 0bd)) "
            + "from TrainBooking t where upper(t.irctcBookingStatus) in " + BookingStatusGroups.CANCELLED
            + " and t.createdAt >= :from and t.createdAt <= :to and " + TenantClauses.T + " group by t.jClass order by count(t.id) desc")
    List<TrainClassStatsRow> findCancelledClassStatsBetween(@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    /** All bookings by class. */
    @Query("select new com.railcab.train.booking.repository.TrainClassStatsRow(t.jClass, count(t.id), coalesce(sum(t.totalAmount), 0bd)) "
            + "from TrainBooking t where t.createdAt >= :from and t.createdAt <= :to and " + TenantClauses.T
            + " group by t.jClass order by count(t.id) desc")
    List<TrainClassStatsRow> findClassDistributionBetween(@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    /** Performance summary. */
    @Query("select new com.railcab.train.booking.repository.PerformanceStats("
            + "count(t.id), count(case when upper(t.irctcBookingStatus) in " + BookingStatusGroups.CONFIRMED + " then t.id end), "
            + "count(case when upper(t.irctcBookingStatus) in " + BookingStatusGroups.CANCELLED + " then t.id end), "
            + "count(case when upper(t.irctcBookingStatus) in " + BookingStatusGroups.CANCELLED
            + " and upper(t.localPaymentStatus) = 'REFUNDED' then t.id end)) "
            + "from TrainBooking t where t.createdAt >= :from and t.createdAt <= :to and " + TenantClauses.T)
    PerformanceStats findPerformanceStatsBetween(@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    /** Performance time series rows. */
    @Query("select new com.railcab.train.booking.repository.PerformanceTimeRow(t.createdAt, t.irctcBookingStatus, t.localPaymentStatus) "
            + "from TrainBooking t where t.createdAt >= :from and t.createdAt <= :to and " + TenantClauses.T)
    List<PerformanceTimeRow> findPerformanceTimeSeriesBetween(@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    /** Bookings due for a reconciliation check. */
    @Query("select t from TrainBooking t where upper(t.irctcBookingStatus) = 'PENDING' "
            + "and (t.nextReconciliationAt is null or t.nextReconciliationAt <= :now) and " + TenantClauses.T
            + " order by t.createdAt asc")
    List<TrainBooking> findDueForReconciliation(@Param("now") OffsetDateTime now, Pageable pageable);

    /** Reconciliation queue for one IRCTC status. */
    @Query(value = "select t from TrainBooking t where upper(t.irctcBookingStatus) = :status and " + TenantClauses.T
            + " order by t.nextReconciliationAt asc, t.id asc",
            countQuery = "select count(t) from TrainBooking t where upper(t.irctcBookingStatus) = :status and "
                    + TenantClauses.T)
    Page<TrainBooking> findReconciliationQueue(@Param("status") String status, Pageable pageable);

    /** Captured payment but failed or unknown IRCTC outcome. */
    @Query("select t from TrainBooking t where t.razorpayPaymentId is not null "
            + "and upper(t.irctcBookingStatus) in " + BookingStatusGroups.FAILED + " and " + TenantClauses.T
            + " order by t.createdAt desc")
    List<TrainBooking> findFailedWithCapturedPayment(Pageable pageable);

    /** Orders created but never verified. */
    @Query("select t from TrainBooking t where upper(t.localPaymentStatus) = 'PENDING' "
            + "and t.razorpayOrderId is not null and t.createdAt < :before and " + TenantClauses.T
            + " order by t.createdAt asc")
    List<TrainBooking> findPaymentPendingCreatedBefore(@Param("before") OffsetDateTime before, Pageable pageable);

    /** Paid but IRCTC outcome missing for a while. */
    @Query("select t from TrainBooking t where upper(t.localPaymentStatus) = 'PAID' "
            + "and upper(t.irctcBookingStatus) = 'PENDING' and t.pnr is null and t.updatedAt < :before and "
            + TenantClauses.T + " order by t.updatedAt asc")
    List<TrainBooking> findPaidAwaitingIrctcUpdatedBefore(@Param("before") OffsetDateTime before, Pageable pageable);

    /** Paid with no PNR ever issued. */
    @Query("select t from TrainBooking t where t.pnr is null and upper(t.localPaymentStatus) = 'PAID' and "
            + TenantClauses.T + " order by t.createdAt desc")
    List<TrainBooking> findStuckRefunds(Pageable pageable);

    /** Refunded or cancelled bookings. */
    @Query("select t from TrainBooking t where (upper(t.localPaymentStatus) = 'REFUNDED' "
            + "or upper(t.irctcBookingStatus) in " + BookingStatusGroups.CANCELLED + ") and " + TenantClauses.T
            + " order by t.createdAt desc")
    List<TrainBooking> findRefundEligible(Pageable pageable);

    /** Cancelled bookings still awaiting refund. */
    @Query("select t from TrainBooking t where upper(t.irctcBookingStatus) in " + BookingStatusGroups.CANCELLED
            + " and upper(t.localPaymentStatus) <> 'REFUNDED' and " + TenantClauses.T
            + " order by t.createdAt desc")
    List<TrainBooking> findTdrPending(Pageable pageable);

    /** Bookings in a refund state. */
    @Query("select t from TrainBooking t where upper(t.refundStatus) = :status and " + TenantClauses.T
            + " order by t.createdAt asc")
    List<TrainBooking> findByRefundStatus(@Param("status") String status, Pageable pageable);

    /** Bookings flagged for refund and not yet refunded. */
    @Query("select t from TrainBooking t where t.refundFlaggedAt is not null "
            + "and upper(t.refundStatus) in ('NONE','PENDING','FAILED') and " + TenantClauses.T
            + " order by t.refundFlaggedAt asc")
    List<TrainBooking> findFlaggedForRefund(Pageable pageable);

    /** Upcoming tab. */
    @Query("select t from TrainBooking t where t.userId = :userId and t.journeyDate >= :today "
            + "and upper(t.irctcBookingStatus) not in :excluded and upper(t.localPaymentStatus) not in :excluded and "
            + TenantClauses.T + " order by t.journeyDate asc, t.id asc")
    List<TrainBooking> findUpcomingForUser(@Param("userId") String userId, @Param("today") LocalDate today,
                                           @Param("excluded") List<String> excluded, Pageable pageable);

    /** Past tab. */
    @Query("select t from TrainBooking t where t.userId = :userId and t.journeyDate < :today "
            + "and upper(t.irctcBookingStatus) not in :excluded and upper(t.localPaymentStatus) not in :excluded and "
            + TenantClauses.T + " order by t.journeyDate desc, t.id desc")
    List<TrainBooking> findPastForUser(@Param("userId") String userId, @Param("today") LocalDate today,
                                       @Param("excluded") List<String> excluded, Pageable pageable);

    /** Cancelled tab. */
    @Query("select t from TrainBooking t where t.userId = :userId and "
            + "(upper(t.irctcBookingStatus) in :canceled or upper(t.localPaymentStatus) in :canceled) and "
            + TenantClauses.T + " order by t.journeyDate asc, t.id asc")
    List<TrainBooking> findCanceledForUser(@Param("userId") String userId, @Param("canceled") List<String> canceled,
                                           Pageable pageable);
}
