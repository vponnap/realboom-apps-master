package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.franchise.FranchiseProposalEvent;
import com.matrimonial.api.repository.FranchiseProposalEventRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

/** JPA adapter of the {@link FranchiseProposalEventRepository} port (MySQL and PostgreSQL). */
@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaFranchiseProposalEventRepositoryImpl implements FranchiseProposalEventRepository {

    private final SpringDataFranchiseProposalEventJpaRepository repository;
    private final FranchiseProposalEventEntityMapper mapper;

    @Override
    public FranchiseProposalEvent save(FranchiseProposalEvent value) {
        return mapper.toDomain(repository.save(mapper.toEntity(value)));
    }

    @Override
    public List<FranchiseProposalEvent> findByProposalIdOrderByAtAsc(String proposalId) {
        return repository.findByProposalIdOrderByAtAsc(proposalId).stream().map(mapper::toDomain).toList();
    }
}
