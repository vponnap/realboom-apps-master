package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.CustomerAgentAssignment;
import com.matrimonial.api.repository.CustomerAgentAssignmentRepository;
import com.matrimonial.api.repository.mapper.CustomerAgentAssignmentMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoCustomerAgentAssignmentRepositoryImpl implements CustomerAgentAssignmentRepository {

    private final SpringDataCustomerAgentAssignmentMongoRepository repository;
    private final CustomerAgentAssignmentMapper mapper;

    @Override
    public CustomerAgentAssignment save(CustomerAgentAssignment assignment) {
        return mapper.toDomain(repository.save(mapper.toDocument(assignment)));
    }

    @Override
    public Optional<CustomerAgentAssignment> findByCustomerUserId(String customerUserId) {
        return repository.findByCustomerUserId(customerUserId).map(mapper::toDomain);
    }

    @Override
    public List<CustomerAgentAssignment> findByTenantIdAndAgentUserId(String tenantId, String agentUserId) {
        return repository.findByTenantIdAndAgentUserId(tenantId, agentUserId).stream().map(mapper::toDomain).toList();
    }
}
