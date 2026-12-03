package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.*;
import com.matrimonial.api.repository.AgentRatingRepository;
import com.matrimonial.api.repository.mapper.AgentRatingMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoAgentRatingRepositoryImpl implements AgentRatingRepository {

    private final SpringDataAgentRatingMongoRepository repository;
    private final AgentRatingMapper mapper;

    @Override
    public AgentRating save(AgentRating agentRating) {
        return mapper.toDomain(repository.save(mapper.toDocument(agentRating)));
    }

    @Override
    public Optional<AgentRating> findById(String id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public Optional<AgentRating> findExisting(String customerUserId, String agentUserId, String proposalId) {
        return (proposalId == null
                ? repository.findByCustomerUserIdAndAgentUserIdAndProposalIdIsNull(customerUserId, agentUserId)
                : repository.findByCustomerUserIdAndAgentUserIdAndProposalId(customerUserId, agentUserId, proposalId)).map(mapper::toDomain);
    }

    @Override
    public List<AgentRating> findByAgentUserId(String agentUserId, int limit) {
        return repository.findByAgentUserId(agentUserId, PageRequest.of(0, limit, Sort.by("createdAt").descending())).stream().map(mapper::toDomain).toList();
    }
}
