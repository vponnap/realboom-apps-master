package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.Refund;
import com.matrimonial.api.repository.RefundRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaRefundRepositoryImpl implements RefundRepository {

    private final SpringDataRefundJpaRepository springDataRefundJpaRepository;
    private final RefundEntityMapper refundEntityMapper;

    @Override
    public Refund save(Refund refund) {
        return refundEntityMapper.toDomain(springDataRefundJpaRepository.save(refundEntityMapper.toEntity(refund)));
    }

    @Override
    public Optional<Refund> findByPaymentTransactionId(String paymentTransactionId) {
        return springDataRefundJpaRepository.findByPaymentTransactionId(paymentTransactionId)
                .map(refundEntityMapper::toDomain);
    }

    @Override
    public List<Refund> findByProfileIdOrderByCreatedAtDesc(String profileId) {
        return springDataRefundJpaRepository.findByProfileIdOrderByCreatedAtDesc(profileId).stream()
                .map(refundEntityMapper::toDomain)
                .toList();
    }

    @Override
    public List<Refund> findAll() {
        return springDataRefundJpaRepository.findAll().stream().map(refundEntityMapper::toDomain).toList();
    }

    @Override
    public List<Refund> findCreatedBetween(Instant from, Instant to) {
        return springDataRefundJpaRepository.findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(from, to).stream()
                .map(refundEntityMapper::toDomain)
                .toList();
    }
}
