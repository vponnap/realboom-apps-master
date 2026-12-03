package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.Complaint;
import org.springframework.stereotype.Component;

@Component
class ComplaintEntityMapper {

    ComplaintEntity toEntity(Complaint d) {
        if (d == null) return null;
        return ComplaintEntity.builder()
                .id(d.getId())
                .tenantId(d.getTenantId())
                .customerUserId(d.getCustomerUserId())
                .agentUserId(d.getAgentUserId())
                .franchiseId(d.getFranchiseId())
                .category(d.getCategory())
                .message(d.getMessage())
                .status(d.getStatus())
                .franchiseDueAt(d.getFranchiseDueAt())
                .resolution(d.getResolution())
                .resolvedByUserId(d.getResolvedByUserId())
                .escalatedAt(d.getEscalatedAt())
                .resolvedAt(d.getResolvedAt())
                .createdAt(d.getCreatedAt())
                .build();
    }

    Complaint toDomain(ComplaintEntity e) {
        if (e == null) return null;
        return Complaint.builder()
                .id(e.getId())
                .tenantId(e.getTenantId())
                .customerUserId(e.getCustomerUserId())
                .agentUserId(e.getAgentUserId())
                .franchiseId(e.getFranchiseId())
                .category(e.getCategory())
                .message(e.getMessage())
                .status(e.getStatus())
                .franchiseDueAt(e.getFranchiseDueAt())
                .resolution(e.getResolution())
                .resolvedByUserId(e.getResolvedByUserId())
                .escalatedAt(e.getEscalatedAt())
                .resolvedAt(e.getResolvedAt())
                .createdAt(e.getCreatedAt())
                .build();
    }
}
