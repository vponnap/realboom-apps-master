package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

interface SpringDataRefundJpaRepository extends JpaRepository<RefundEntity, String> {
    Optional<RefundEntity> findByPaymentTransactionId(String paymentTransactionId);

    List<RefundEntity> findByProfileIdOrderByCreatedAtDesc(String profileId);

    List<RefundEntity> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant from, Instant to);
}
