package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.CreditBalance;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.repository.CreditBalanceRepository;
import com.matrimonial.api.repository.mapper.CreditBalanceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoCreditBalanceRepositoryImpl implements CreditBalanceRepository {

    private final SpringDataCreditBalanceMongoRepository springDataCreditBalanceMongoRepository;
    private final CreditBalanceMapper creditBalanceMapper;

    @Override
    public CreditBalance save(CreditBalance balance) {
        var saved = springDataCreditBalanceMongoRepository.save(creditBalanceMapper.toDocument(balance));
        return creditBalanceMapper.toDomain(saved);
    }

    @Override
    public Optional<CreditBalance> findByProfileIdAndCreditType(String profileId, DomainEnums.CreditType creditType) {
        return springDataCreditBalanceMongoRepository.findByProfileIdAndCreditType(profileId, creditType).map(creditBalanceMapper::toDomain);
    }

    @Override
    public List<CreditBalance> findByProfileId(String profileId) {
        return springDataCreditBalanceMongoRepository.findByProfileId(profileId).stream()
                .map(creditBalanceMapper::toDomain)
                .toList();
    }
}
