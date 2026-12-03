package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.franchise.FranchiseBiodata;
import com.matrimonial.api.repository.FranchiseBiodataRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

/** JPA adapter of the {@link FranchiseBiodataRepository} port (MySQL and PostgreSQL). */
@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaFranchiseBiodataRepositoryImpl implements FranchiseBiodataRepository {

    private final SpringDataFranchiseBiodataJpaRepository repository;
    private final FranchiseBiodataEntityMapper mapper;

    @Override
    public FranchiseBiodata save(FranchiseBiodata value) {
        return mapper.toDomain(repository.save(mapper.toEntity(value)));
    }

    @Override
    public Optional<FranchiseBiodata> findByProfileId(String profileId) {
        return repository.findByProfileId(profileId).map(mapper::toDomain);
    }
}
