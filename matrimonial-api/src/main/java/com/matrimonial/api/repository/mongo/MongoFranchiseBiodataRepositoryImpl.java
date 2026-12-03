package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.franchise.FranchiseBiodata;
import com.matrimonial.api.repository.FranchiseBiodataRepository;
import com.matrimonial.api.repository.mapper.FranchiseBiodataMapper;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

/** Mongo adapter of the {@link FranchiseBiodataRepository} port. */
@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoFranchiseBiodataRepositoryImpl implements FranchiseBiodataRepository {

    private final SpringDataFranchiseBiodataMongoRepository repository;
    private final FranchiseBiodataMapper mapper;

    @Override
    public FranchiseBiodata save(FranchiseBiodata value) {
        return mapper.toDomain(repository.save(mapper.toDocument(value)));
    }

    @Override
    public Optional<FranchiseBiodata> findByProfileId(String profileId) {
        return repository.findByProfileId(profileId).map(mapper::toDomain);
    }
}
