package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.CustomerAgentAssignment;
import org.springframework.stereotype.Component;

@Component
class CustomerAgentAssignmentEntityMapper {

    CustomerAgentAssignmentEntity toEntity(CustomerAgentAssignment a) {
        if (a == null) return null;
        return CustomerAgentAssignmentEntity.builder()
                .id(a.getId()).tenantId(a.getTenantId()).customerUserId(a.getCustomerUserId())
                .agentUserId(a.getAgentUserId()).franchiseId(a.getFranchiseId())
                .previousAgentUserId(a.getPreviousAgentUserId()).assignedAt(a.getAssignedAt())
                .assignedBy(a.getAssignedBy()).reason(a.getReason()).build();
    }

    CustomerAgentAssignment toDomain(CustomerAgentAssignmentEntity e) {
        if (e == null) return null;
        return CustomerAgentAssignment.builder()
                .id(e.getId()).tenantId(e.getTenantId()).customerUserId(e.getCustomerUserId())
                .agentUserId(e.getAgentUserId()).franchiseId(e.getFranchiseId())
                .previousAgentUserId(e.getPreviousAgentUserId()).assignedAt(e.getAssignedAt())
                .assignedBy(e.getAssignedBy()).reason(e.getReason()).build();
    }
}
