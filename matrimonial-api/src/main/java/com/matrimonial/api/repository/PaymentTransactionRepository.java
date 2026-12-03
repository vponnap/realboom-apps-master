package com.matrimonial.api.repository;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.PaymentTransactionSearchCriteria;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PaymentTransactionRepository {
    PaymentTransaction save(PaymentTransaction transaction);

    Optional<PaymentTransaction> findById(String id);

    List<PaymentTransaction> findByProfileIdOrderByCreatedAtDesc(String profileId);

    /** Ops-wide search, newest first. Paged in the query, not in memory - this is unbounded across all customers. */
    Page<PaymentTransaction> search(PaymentTransactionSearchCriteria criteria, Pageable pageable);

    long countByStatus(DomainEnums.PaymentStatus status);

    /** Total amount across transactions in the given status - the only figure ops revenue reporting needs. */
    BigDecimal sumAmountByStatus(DomainEnums.PaymentStatus status);

    /** Analytics: rows created in [from, to) - half-open so adjacent time buckets never double-count. */
    List<PaymentTransaction> findCreatedBetween(Instant from, Instant to);
}
