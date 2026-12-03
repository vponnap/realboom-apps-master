package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.CreditPack;
import com.matrimonial.api.repository.CreditPackRepository;
import com.matrimonial.api.repository.mapper.CreditPackMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoCreditPackRepositoryImpl implements CreditPackRepository {

    private final SpringDataCreditPackMongoRepository springDataCreditPackMongoRepository;
    private final CreditPackMapper creditPackMapper;

    @Override
    public CreditPack save(CreditPack pack) {
        var saved = springDataCreditPackMongoRepository.save(creditPackMapper.toDocument(pack));
        return creditPackMapper.toDomain(saved);
    }

    @Override
    public Optional<CreditPack> findById(String id) {
        return springDataCreditPackMongoRepository.findById(id).map(creditPackMapper::toDomain);
    }

    @Override
    public List<CreditPack> findAll() {
        return springDataCreditPackMongoRepository.findAll().stream()
                .map(creditPackMapper::toDomain)
                .toList();
    }

    @Override
    public List<CreditPack> findByActiveTrue() {
        return springDataCreditPackMongoRepository.findByActiveTrue().stream()
                .map(creditPackMapper::toDomain)
                .toList();
    }
}
