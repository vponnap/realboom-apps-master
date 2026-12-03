package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.CreditGrant;
import com.matrimonial.api.repository.CreditGrantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaCreditGrantRepositoryImpl implements CreditGrantRepository {

    private final SpringDataCreditGrantJpaRepository springDataCreditGrantJpaRepository;
    private final CreditGrantEntityMapper creditGrantEntityMapper;

    @Override
    public CreditGrant save(CreditGrant grant) {
        var saved = springDataCreditGrantJpaRepository.save(creditGrantEntityMapper.toEntity(grant));
        return creditGrantEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<CreditGrant> findByPaymentTransactionId(String paymentTransactionId) {
        return springDataCreditGrantJpaRepository.findByPaymentTransactionId(paymentTransactionId).map(creditGrantEntityMapper::toDomain);
    }
}
