package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.CreditBalance;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.repository.CreditBalanceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaCreditBalanceRepositoryImpl implements CreditBalanceRepository {

    private final SpringDataCreditBalanceJpaRepository springDataCreditBalanceJpaRepository;
    private final CreditBalanceEntityMapper creditBalanceEntityMapper;

    @Override
    public CreditBalance save(CreditBalance balance) {
        var saved = springDataCreditBalanceJpaRepository.save(creditBalanceEntityMapper.toEntity(balance));
        return creditBalanceEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<CreditBalance> findByProfileIdAndCreditType(String profileId, DomainEnums.CreditType creditType) {
        return springDataCreditBalanceJpaRepository.findByProfileIdAndCreditType(profileId, creditType).map(creditBalanceEntityMapper::toDomain);
    }

    @Override
    public List<CreditBalance> findByProfileId(String profileId) {
        return springDataCreditBalanceJpaRepository.findByProfileId(profileId).stream()
                .map(creditBalanceEntityMapper::toDomain)
                .toList();
    }
}
