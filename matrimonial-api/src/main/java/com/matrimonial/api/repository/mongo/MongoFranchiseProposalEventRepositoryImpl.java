package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.franchise.FranchiseProposalEvent;
import com.matrimonial.api.repository.FranchiseProposalEventRepository;
import com.matrimonial.api.repository.mapper.FranchiseProposalEventMapper;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

/** Mongo adapter of the {@link FranchiseProposalEventRepository} port. */
@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoFranchiseProposalEventRepositoryImpl implements FranchiseProposalEventRepository {

    private final SpringDataFranchiseProposalEventMongoRepository repository;
    private final FranchiseProposalEventMapper mapper;

    @Override
    public FranchiseProposalEvent save(FranchiseProposalEvent value) {
        return mapper.toDomain(repository.save(mapper.toDocument(value)));
    }

    @Override
    public List<FranchiseProposalEvent> findByProposalIdOrderByAtAsc(String proposalId) {
        return repository.findByProposalIdOrderByAtAsc(proposalId).stream().map(mapper::toDomain).toList();
    }
}
