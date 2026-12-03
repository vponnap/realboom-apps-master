package com.matrimonial.api.repository;

import com.matrimonial.api.domain.Refund;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface RefundRepository {
    Refund save(Refund refund);

    Optional<Refund> findByPaymentTransactionId(String paymentTransactionId);

    List<Refund> findByProfileIdOrderByCreatedAtDesc(String profileId);

    List<Refund> findAll();

    /** Analytics: rows created in [from, to) - half-open so adjacent time buckets never double-count. */
    List<Refund> findCreatedBetween(Instant from, Instant to);
}
