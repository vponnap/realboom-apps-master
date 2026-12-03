package com.railcab.train.booking.repository;

import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.common.PageResult;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Persistence port for {@link TrainBooking}. Exposes no Spring Data types: pages are plain
 * zero-based {@code page}/{@code size} ints and results are {@link PageResult}s; "top N" lookups take
 * a {@code limit}. Status arguments are compared case-insensitively.
 *
 * <p>{@link #save(TrainBooking)} propagates
 * {@link org.springframework.dao.OptimisticLockingFailureException} when the row was changed
 * concurrently, and {@link org.springframework.dao.DataIntegrityViolationException} when a unique
 * constraint (client txn id, Razorpay ids, refund reference) is violated.
 */
public interface TrainBookingRepository {

    /**
     * Inserts or updates a booking (optimistic-locked on {@code version}).
     *
     * @param booking the booking
     * @return the managed, saved booking
     */
    TrainBooking save(TrainBooking booking);

    /**
     * Inserts or updates a booking and flushes immediately, so constraint and version conflicts
     * surface at this call instead of at transaction commit.
     *
     * @param booking the booking
     * @return the managed, saved booking
     */
    TrainBooking saveAndFlush(TrainBooking booking);

    /**
     * Finds by surrogate id.
     *
     * @param id the booking id
     * @return the booking, if any
     */
    Optional<TrainBooking> findById(Long id);

    /**
     * Finds a booking by its external reference.
     *
     * @param clientTxnId the client transaction id
     * @return the booking, if any
     */
    Optional<TrainBooking> findByClientTxnId(String clientTxnId);

    /**
     * Finds a booking by external reference, restricted to its owner.
     *
     * @param clientTxnId the client transaction id
     * @param userId      the owner's UAM user id
     * @return the booking, if it exists and belongs to the user
     */
    Optional<TrainBooking> findByClientTxnIdAndUserId(String clientTxnId, String userId);

    /**
     * Tells whether a booking with the external reference exists.
     *
     * @param clientTxnId the client transaction id
     * @return true if one exists
     */
    boolean existsByClientTxnId(String clientTxnId);

    /**
     * Finds the newest booking with the given PNR (PNR is not unique across cancelled/re-booked rows).
     *
     * @param pnr the PNR
     * @return the booking, if any
     */
    Optional<TrainBooking> findByPnr(String pnr);

    /**
     * Finds by Razorpay order id (unique).
     *
     * @param razorpayOrderId the order id
     * @return the booking, if any
     */
    Optional<TrainBooking> findByRazorpayOrderId(String razorpayOrderId);

    /**
     * Finds by Razorpay payment id (unique).
     *
     * @param razorpayPaymentId the payment id
     * @return the booking, if any
     */
    Optional<TrainBooking> findByRazorpayPaymentId(String razorpayPaymentId);

    /**
     * Finds by refund idempotency reference (unique).
     *
     * @param refundReference the refund reference
     * @return the booking, if any
     */
    Optional<TrainBooking> findByRefundReference(String refundReference);

    /**
     * Atomically marks the IRCTC return link as used. Succeeds only when the nonce matches and was not
     * consumed before, so a replayed callback gets 0. Bumps {@code version} like a normal update.
     *
     * @param clientTxnId the booking reference
     * @param nonce       the nonce carried by the callback
     * @param consumedAt  the consumption time
     * @return rows updated: 1 on first valid use, 0 otherwise
     */
    int consumeCallbackNonce(String clientTxnId, String nonce, OffsetDateTime consumedAt);

    // ---- admin lists ----

    /**
     * Admin list, newest first.
     *
     * @param filter the filter (see {@link TrainBookingAdminFilter})
     * @param page   zero-based page
     * @param size   page size
     * @return the page of bookings
     */
    PageResult<TrainBooking> searchForAdmin(TrainBookingAdminFilter filter, int page, int size);

    /**
     * Admin export: up to {@code limit} matching bookings, newest first.
     *
     * @param filter the filter
     * @param limit  maximum rows
     * @return the bookings
     */
    List<TrainBooking> findAllForAdmin(TrainBookingAdminFilter filter, int limit);

    /**
     * Unfiltered per-status counts (admin tab badges).
     *
     * @return one row per distinct IRCTC status
     */
    List<TrainBookingStatusCountRow> countByIrctcBookingStatus();

    // ---- dashboard ----

    /**
     * Aggregates for bookings created at or after {@code from}.
     *
     * @param from window start
     * @return the stats
     */
    TrainDashboardTodayStats findTodayStats(OffsetDateTime from);

    /**
     * Aggregates for bookings created in {@code [from, to)}.
     *
     * @param from window start, inclusive
     * @param to   window end, exclusive
     * @return the stats
     */
    TrainDashboardYesterdayStats findYesterdayStats(OffsetDateTime from, OffsetDateTime to);

    /**
     * Distinct users who booked at or after {@code from}.
     *
     * @param from window start
     * @return the count
     */
    long countDistinctUsersSince(OffsetDateTime from);

    /**
     * Distinct users who booked in {@code [from, to)}.
     *
     * @param from window start, inclusive
     * @param to   window end, exclusive
     * @return the count
     */
    long countDistinctUsersBetween(OffsetDateTime from, OffsetDateTime to);

    /**
     * Bookings in the given local payment status that were updated at or after {@code from}.
     *
     * @param localPaymentStatus the status, case-insensitive
     * @param from               earliest update time
     * @return the count
     */
    long countByLocalPaymentStatusUpdatedSince(String localPaymentStatus, OffsetDateTime from);

    /**
     * Raw trend rows for bookings created at or after {@code from}.
     *
     * @param from window start
     * @return the rows
     */
    List<TrainBookingTrendRow> findTrendSince(OffsetDateTime from);

    // ---- reports ----

    /**
     * TDR summary over cancelled bookings created in {@code [from, to]}.
     *
     * @param from window start, inclusive
     * @param to   window end, inclusive
     * @return the stats
     */
    TdrSummaryStats findTdrSummaryBetween(OffsetDateTime from, OffsetDateTime to);

    /**
     * Raw TDR time-series rows for cancelled bookings created in {@code [from, to]}.
     *
     * @param from window start, inclusive
     * @param to   window end, inclusive
     * @return the rows
     */
    List<TdrTimeRow> findTdrTimeSeriesBetween(OffsetDateTime from, OffsetDateTime to);

    /**
     * Cancelled bookings grouped by class, biggest first.
     *
     * @param from window start, inclusive
     * @param to   window end, inclusive
     * @return the rows
     */
    List<TrainClassStatsRow> findCancelledClassStatsBetween(OffsetDateTime from, OffsetDateTime to);

    /**
     * All bookings grouped by class, biggest first.
     *
     * @param from window start, inclusive
     * @param to   window end, inclusive
     * @return the rows
     */
    List<TrainClassStatsRow> findClassDistributionBetween(OffsetDateTime from, OffsetDateTime to);

    /**
     * Performance summary over bookings created in {@code [from, to]}.
     *
     * @param from window start, inclusive
     * @param to   window end, inclusive
     * @return the stats
     */
    PerformanceStats findPerformanceStatsBetween(OffsetDateTime from, OffsetDateTime to);

    /**
     * Raw performance time-series rows.
     *
     * @param from window start, inclusive
     * @param to   window end, inclusive
     * @return the rows
     */
    List<PerformanceTimeRow> findPerformanceTimeSeriesBetween(OffsetDateTime from, OffsetDateTime to);

    // ---- reconciliation / payments / refunds ----

    /**
     * Reconciliation cycle query: bookings still PENDING at IRCTC whose next check is due (never
     * scheduled, or {@code next_reconciliation_at <= now}), oldest created first.
     *
     * @param now   the current time
     * @param limit maximum rows
     * @return the due bookings
     */
    List<TrainBooking> findDueForReconciliation(OffsetDateTime now, int limit);

    /**
     * Admin reconciliation queue: bookings in an IRCTC status ordered by next reconciliation time.
     *
     * @param irctcBookingStatus the status, case-insensitive
     * @param page               zero-based page
     * @param size               page size
     * @return the page
     */
    PageResult<TrainBooking> findReconciliationQueue(String irctcBookingStatus, int page, int size);

    /**
     * Money captured at Razorpay but the IRCTC booking failed or has no status (needs manual review).
     *
     * @param limit maximum rows
     * @return the bookings, newest first
     */
    List<TrainBooking> findFailedWithCapturedPayment(int limit);

    /**
     * Payments stuck before verification: an order exists, payment is still PENDING and the booking
     * is older than {@code createdBefore}.
     *
     * @param createdBefore only bookings created before this
     * @param limit         maximum rows
     * @return the bookings, oldest first
     */
    List<TrainBooking> findPaymentPendingCreatedBefore(OffsetDateTime createdBefore, int limit);

    /**
     * Paid bookings that never got an IRCTC outcome: payment PAID, IRCTC PENDING, no PNR, and not
     * touched since {@code updatedBefore}.
     *
     * @param updatedBefore only bookings last updated before this
     * @param limit         maximum rows
     * @return the bookings, oldest first
     */
    List<TrainBooking> findPaidAwaitingIrctcUpdatedBefore(OffsetDateTime updatedBefore, int limit);

    /**
     * Paid bookings where no PNR was ever issued (admin "stuck refunds").
     *
     * @param limit maximum rows
     * @return the bookings, newest first
     */
    List<TrainBooking> findStuckRefunds(int limit);

    /**
     * Refunded, cancelled or partially cancelled bookings (admin refunds list).
     *
     * @param limit maximum rows
     * @return the bookings, newest first
     */
    List<TrainBooking> findRefundEligible(int limit);

    /**
     * Cancelled bookings whose payment has not been refunded yet (admin TDR list).
     *
     * @param limit maximum rows
     * @return the bookings, newest first
     */
    List<TrainBooking> findTdrPending(int limit);

    /**
     * Bookings in a refund state (NONE/PENDING/PROCESSING/REFUNDED/FAILED), oldest first.
     *
     * @param refundStatus the refund status, case-insensitive
     * @param limit        maximum rows
     * @return the bookings
     */
    List<TrainBooking> findByRefundStatus(String refundStatus, int limit);

    /**
     * Bookings flagged for refund ({@code refund_flagged_at} set) whose refund is still NONE,
     * PENDING or FAILED, oldest flag first.
     *
     * @param limit maximum rows
     * @return the bookings
     */
    List<TrainBooking> findFlaggedForRefund(int limit);

    // ---- user ticket tabs ----

    /**
     * Upcoming journeys of a user (journey date on/after today), soonest first.
     *
     * @param userId           the owner
     * @param today            today's date
     * @param excludedStatuses statuses (checked on both IRCTC and payment status) to hide
     * @param page             zero-based page
     * @param size             page size
     * @return the bookings
     */
    List<TrainBooking> findUpcomingForUser(String userId, LocalDate today, List<String> excludedStatuses, int page, int size);

    /**
     * Past journeys of a user (journey date before today), most recent first.
     *
     * @param userId           the owner
     * @param today            today's date
     * @param excludedStatuses statuses (checked on both IRCTC and payment status) to hide
     * @param page             zero-based page
     * @param size             page size
     * @return the bookings
     */
    List<TrainBooking> findPastForUser(String userId, LocalDate today, List<String> excludedStatuses, int page, int size);

    /**
     * Cancelled/refunded journeys of a user (IRCTC or payment status in the given set), soonest first.
     *
     * @param userId           the owner
     * @param canceledStatuses statuses that count as cancelled
     * @param page             zero-based page
     * @param size             page size
     * @return the bookings
     */
    List<TrainBooking> findCanceledForUser(String userId, List<String> canceledStatuses, int page, int size);

    /**
     * A user's bookings, newest first.
     *
     * @param userId the owner
     * @param page   zero-based page
     * @param size   page size
     * @return the page
     */
    PageResult<TrainBooking> findByUserId(String userId, int page, int size);
}
