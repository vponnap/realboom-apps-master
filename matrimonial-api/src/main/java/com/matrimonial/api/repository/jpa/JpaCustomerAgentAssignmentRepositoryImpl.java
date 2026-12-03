package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.CustomerAgentAssignment;
import com.matrimonial.api.repository.CustomerAgentAssignmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaCustomerAgentAssignmentRepositoryImpl implements CustomerAgentAssignmentRepository {

    private final SpringDataCustomerAgentAssignmentJpaRepository repository;
    private final CustomerAgentAssignmentEntityMapper mapper;

    @Override
    public CustomerAgentAssignment save(CustomerAgentAssignment assignment) {
        return mapper.toDomain(repository.save(mapper.toEntity(assignment)));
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
