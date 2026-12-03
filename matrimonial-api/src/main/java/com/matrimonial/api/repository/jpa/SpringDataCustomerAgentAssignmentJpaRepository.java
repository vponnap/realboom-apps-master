package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

interface SpringDataCustomerAgentAssignmentJpaRepository extends JpaRepository<CustomerAgentAssignmentEntity, String> {
    Optional<CustomerAgentAssignmentEntity> findByCustomerUserId(String customerUserId);

    List<CustomerAgentAssignmentEntity> findByTenantIdAndAgentUserId(String tenantId, String agentUserId);
}
