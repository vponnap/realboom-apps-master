package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.Refund;
import com.matrimonial.api.repository.RefundRepository;
import com.matrimonial.api.repository.mapper.RefundMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoRefundRepositoryImpl implements RefundRepository {

    private final SpringDataRefundMongoRepository springDataRefundMongoRepository;
    private final RefundMapper refundMapper;

    @Override
    public Refund save(Refund refund) {
        return refundMapper.toDomain(springDataRefundMongoRepository.save(refundMapper.toDocument(refund)));
    }

    @Override
    public Optional<Refund> findByPaymentTransactionId(String paymentTransactionId) {
        return springDataRefundMongoRepository.findByPaymentTransactionId(paymentTransactionId)
                .map(refundMapper::toDomain);
    }

    @Override
    public List<Refund> findByProfileIdOrderByCreatedAtDesc(String profileId) {
        return springDataRefundMongoRepository.findByProfileIdOrderByCreatedAtDesc(profileId).stream()
                .map(refundMapper::toDomain)
                .toList();
    }

    @Override
    public List<Refund> findAll() {
        return springDataRefundMongoRepository.findAll().stream().map(refundMapper::toDomain).toList();
    }

    @Override
    public List<Refund> findCreatedBetween(Instant from, Instant to) {
        return springDataRefundMongoRepository.findCreatedBetween(from, to).stream()
                .map(refundMapper::toDomain)
                .toList();
    }
}
