package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.math.BigDecimal;import java.time.Instant;
import java.util.List;

interface SpringDataPaymentTransactionJpaRepository
        extends JpaRepository<PaymentTransactionEntity, String>, JpaSpecificationExecutor<PaymentTransactionEntity> {

    List<PaymentTransactionEntity> findByProfileIdOrderByCreatedAtDesc(String profileId);

    List<PaymentTransactionEntity> findByStatus(DomainEnums.PaymentStatus status);

    long countByStatus(DomainEnums.PaymentStatus status);

    List<PaymentTransactionEntity> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant from, Instant to);
}
