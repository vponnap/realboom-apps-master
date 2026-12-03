package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.CreditGrant;
import com.matrimonial.api.repository.CreditGrantRepository;
import com.matrimonial.api.repository.mapper.CreditGrantMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoCreditGrantRepositoryImpl implements CreditGrantRepository {

    private final SpringDataCreditGrantMongoRepository springDataCreditGrantMongoRepository;
    private final CreditGrantMapper creditGrantMapper;

    @Override
    public CreditGrant save(CreditGrant grant) {
        var saved = springDataCreditGrantMongoRepository.save(creditGrantMapper.toDocument(grant));
        return creditGrantMapper.toDomain(saved);
    }

    @Override
    public Optional<CreditGrant> findByPaymentTransactionId(String paymentTransactionId) {
        return springDataCreditGrantMongoRepository.findByPaymentTransactionId(paymentTransactionId).map(creditGrantMapper::toDomain);
    }
}
