package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.CustomerAgentAssignment;
import com.matrimonial.api.repository.document.CustomerAgentAssignmentDocument;
import org.springframework.stereotype.Component;

@Component
public class CustomerAgentAssignmentMapper {

    public CustomerAgentAssignmentDocument toDocument(CustomerAgentAssignment a) {
        if (a == null) return null;
        return CustomerAgentAssignmentDocument.builder()
                .id(a.getId()).tenantId(a.getTenantId()).customerUserId(a.getCustomerUserId())
                .agentUserId(a.getAgentUserId()).franchiseId(a.getFranchiseId())
                .previousAgentUserId(a.getPreviousAgentUserId()).assignedAt(a.getAssignedAt())
                .assignedBy(a.getAssignedBy()).reason(a.getReason()).build();
    }

    public CustomerAgentAssignment toDomain(CustomerAgentAssignmentDocument d) {
        if (d == null) return null;
        return CustomerAgentAssignment.builder()
                .id(d.getId()).tenantId(d.getTenantId()).customerUserId(d.getCustomerUserId())
                .agentUserId(d.getAgentUserId()).franchiseId(d.getFranchiseId())
                .previousAgentUserId(d.getPreviousAgentUserId()).assignedAt(d.getAssignedAt())
                .assignedBy(d.getAssignedBy()).reason(d.getReason()).build();
    }
}
