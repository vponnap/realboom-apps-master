package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.CreditPack;
import com.matrimonial.api.repository.CreditPackRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaCreditPackRepositoryImpl implements CreditPackRepository {

    private final SpringDataCreditPackJpaRepository springDataCreditPackJpaRepository;
    private final CreditPackEntityMapper creditPackEntityMapper;

    @Override
    public CreditPack save(CreditPack pack) {
        var saved = springDataCreditPackJpaRepository.save(creditPackEntityMapper.toEntity(pack));
        return creditPackEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<CreditPack> findById(String id) {
        return springDataCreditPackJpaRepository.findById(id).map(creditPackEntityMapper::toDomain);
    }

    @Override
    public List<CreditPack> findAll() {
        return springDataCreditPackJpaRepository.findAll().stream()
                .map(creditPackEntityMapper::toDomain)
                .toList();
    }

    @Override
    public List<CreditPack> findByActiveTrue() {
        return springDataCreditPackJpaRepository.findByActiveTrue().stream()
                .map(creditPackEntityMapper::toDomain)
                .toList();
    }
}
