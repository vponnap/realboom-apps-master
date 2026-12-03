package com.matrimonial.api.repository.mapper;

import com.matrimonial.api.domain.Complaint;
import com.matrimonial.api.repository.document.ComplaintDocument;
import org.springframework.stereotype.Component;

@Component
public class ComplaintMapper {

    public ComplaintDocument toDocument(Complaint d) {
        if (d == null) return null;
        return ComplaintDocument.builder()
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

    public Complaint toDomain(ComplaintDocument d) {
        if (d == null) return null;
        return Complaint.builder()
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
}
