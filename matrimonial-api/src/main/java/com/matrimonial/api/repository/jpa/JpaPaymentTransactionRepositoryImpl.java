package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.PaymentTransactionSearchCriteria;
import com.matrimonial.api.repository.PaymentTransactionRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.ArrayList;import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaPaymentTransactionRepositoryImpl implements PaymentTransactionRepository {

    private final SpringDataPaymentTransactionJpaRepository springDataPaymentTransactionJpaRepository;
    private final PaymentTransactionEntityMapper paymentTransactionEntityMapper;

    @Override
    public PaymentTransaction save(PaymentTransaction transaction) {
        var saved = springDataPaymentTransactionJpaRepository.save(paymentTransactionEntityMapper.toEntity(transaction));
        return paymentTransactionEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<PaymentTransaction> findById(String id) {
        return springDataPaymentTransactionJpaRepository.findById(id).map(paymentTransactionEntityMapper::toDomain);
    }

    @Override
    public List<PaymentTransaction> findByProfileIdOrderByCreatedAtDesc(String profileId) {
        return springDataPaymentTransactionJpaRepository.findByProfileIdOrderByCreatedAtDesc(profileId).stream()
                .map(paymentTransactionEntityMapper::toDomain)
                .toList();
    }

    @Override
    public Page<PaymentTransaction> search(PaymentTransactionSearchCriteria criteria, Pageable pageable) {
        Pageable sorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return springDataPaymentTransactionJpaRepository.findAll(toSpecification(criteria), sorted)
                .map(paymentTransactionEntityMapper::toDomain);
    }

    @Override
    public long countByStatus(DomainEnums.PaymentStatus status) {
        return springDataPaymentTransactionJpaRepository.countByStatus(status);
    }

    @Override
    public BigDecimal sumAmountByStatus(DomainEnums.PaymentStatus status) {
        // Summed in the application rather than with a JPQL SUM, to stay symmetrical with the
        // Mongo implementation and keep BigDecimal precision entirely in Java's hands.
        return springDataPaymentTransactionJpaRepository.findByStatus(status).stream()
                .map(PaymentTransactionEntity::getAmount)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private Specification<PaymentTransactionEntity> toSpecification(PaymentTransactionSearchCriteria criteria) {
        return (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (criteria.profileId() != null) {
                predicates.add(builder.equal(root.get("profileId"), criteria.profileId()));
            }
            if (criteria.status() != null) {
                predicates.add(builder.equal(root.get("status"), criteria.status()));
            }
            if (criteria.type() != null) {
                predicates.add(builder.equal(root.get("type"), criteria.type()));
            }
            if (criteria.gatewayType() != null) {
                predicates.add(builder.equal(root.get("gatewayType"), criteria.gatewayType()));
            }
            if (criteria.createdFrom() != null) {
                predicates.add(builder.greaterThanOrEqualTo(root.get("createdAt"), criteria.createdFrom()));
            }
            if (criteria.createdTo() != null) {
                predicates.add(builder.lessThan(root.get("createdAt"), criteria.createdTo()));
            }
            return predicates.isEmpty() ? null : builder.and(predicates.toArray(Predicate[]::new));
        };
    }

    @Override
    public List<PaymentTransaction> findCreatedBetween(Instant from, Instant to) {
        return springDataPaymentTransactionJpaRepository.findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(from, to).stream()
                .map(paymentTransactionEntityMapper::toDomain)
                .toList();
    }
}
