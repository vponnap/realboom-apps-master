package com.matrimonial.api.repository;

import com.matrimonial.api.domain.CustomerAgentAssignment;

import java.util.List;
import java.util.Optional;

/** Port for the current managing agent of each customer. */
public interface CustomerAgentAssignmentRepository {
    CustomerAgentAssignment save(CustomerAgentAssignment assignment);

    Optional<CustomerAgentAssignment> findByCustomerUserId(String customerUserId);

    /** The customers an agent currently manages, within one organization. */
    List<CustomerAgentAssignment> findByTenantIdAndAgentUserId(String tenantId, String agentUserId);
}
