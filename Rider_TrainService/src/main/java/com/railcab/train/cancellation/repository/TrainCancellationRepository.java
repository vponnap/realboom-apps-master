package com.railcab.train.cancellation.repository;

import com.railcab.train.cancellation.persistence.TrainCancellation;
import com.railcab.train.common.PageResult;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Persistence port for {@link TrainCancellation}. {@code save} propagates
 * {@link org.springframework.dao.OptimisticLockingFailureException} on concurrent updates.
 */
public interface TrainCancellationRepository {

    /**
     * Inserts or updates a cancellation.
     *
     * @param cancellation the cancellation
     * @return the saved cancellation
     */
    TrainCancellation save(TrainCancellation cancellation);

    /**
     * Finds by surrogate id.
     *
     * @param id the cancellation id
     * @return the cancellation, if any
     */
    Optional<TrainCancellation> findById(Long id);

    /**
     * Finds by the agent-side cancellation transaction id (unique).
     *
     * @param agentCanTxnId the id sent to IRCTC
     * @return the cancellation, if any
     */
    Optional<TrainCancellation> findByAgentCanTxnId(String agentCanTxnId);

    /**
     * All cancellations of a booking, oldest first.
     *
     * @param bookingId the booking id
     * @return the cancellations
     */
    List<TrainCancellation> findByBookingId(Long bookingId);

    /**
     * Number of cancellations of a booking.
     *
     * @param bookingId the booking id
     * @return the count
     */
    long countByBookingId(Long bookingId);

    /**
     * Total refund IRCTC owes across a booking's cancellations.
     *
     * @param bookingId the booking id
     * @return the sum, zero when there are none
     */
    BigDecimal sumRefundAmountByBookingId(Long bookingId);

    /**
     * TDR filings only (rows whose agent id starts with {@code idPrefix}), newest first.
     *
     * @param idPrefix  the TDR agent-id prefix
     * @param tdrStatus optional TDR status filter, case-insensitive; null for all
     * @param page      zero-based page
     * @param size      page size
     * @return the page
     */
    PageResult<TrainCancellation> findTdrFilings(String idPrefix, String tdrStatus, int page, int size);

    /**
     * TDR list: cancellations in a TDR state, newest first.
     *
     * @param tdrStatus the TDR status, case-insensitive
     * @param page      zero-based page
     * @param size      page size
     * @return the page
     */
    PageResult<TrainCancellation> findByTdrStatus(String tdrStatus, int page, int size);
}
