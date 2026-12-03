package com.railcab.train.cancellation.repository;

import com.railcab.train.persistence.TenantClauses;
import com.railcab.train.cancellation.persistence.TrainCancellation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/** Spring Data repository behind {@link TrainCancellationJpaAdapter}. */
public interface TrainCancellationJpaRepository extends JpaRepository<TrainCancellation, Long> {

    /** Finds by agent-side cancellation id. */
    Optional<TrainCancellation> findByAgentCanTxnId(String agentCanTxnId);

    /** A booking's cancellations, oldest first. */
    List<TrainCancellation> findByBookingIdOrderByCancelledAtAscIdAsc(Long bookingId);

    /** Number of cancellations of a booking. */
    long countByBookingId(Long bookingId);

    /** Sum of the refunds owed for a booking. */
    @Query("select coalesce(sum(c.refundAmount), 0bd) from TrainCancellation c where c.bookingId = :bookingId")
    BigDecimal sumRefundAmountByBookingId(@Param("bookingId") Long bookingId);

    /** TDR filings (rows whose agent id starts with the TDR prefix), optionally by status, newest first. */
    @Query(value = "select c from TrainCancellation c where c.agentCanTxnId like :prefix and (:status is null or upper(c.tdrStatus) = :status) and "
            + TenantClauses.C + " order by c.createdAt desc, c.id desc",
            countQuery = "select count(c) from TrainCancellation c where c.agentCanTxnId like :prefix and (:status is null or upper(c.tdrStatus) = :status) and "
                    + TenantClauses.C)
    Page<TrainCancellation> findTdrFilings(@Param("prefix") String prefix, @Param("status") String status, Pageable pageable);

    /** Cancellations in a TDR state, newest first. */
    @Query(value = "select c from TrainCancellation c where upper(c.tdrStatus) = :status and " + TenantClauses.C
            + " order by c.createdAt desc, c.id desc",
            countQuery = "select count(c) from TrainCancellation c where upper(c.tdrStatus) = :status and " + TenantClauses.C)
    Page<TrainCancellation> findByTdrStatus(@Param("status") String status, Pageable pageable);
}
