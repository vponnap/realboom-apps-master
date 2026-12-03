package com.matrimonial.api.dto;

import com.matrimonial.api.domain.Complaint;
import com.matrimonial.api.domain.ComplaintCategory;
import com.matrimonial.api.domain.ComplaintStatus;

import java.time.Instant;

/** A complaint. The customer's own view leaves out who they are; staff see the customer's user id and name. */
public record ComplaintResponse(String id, ComplaintCategory category, String message, ComplaintStatus status, String agentUserId,
                                String franchiseId, String customerUserId, String customerName, String resolution, Instant createdAt,
                                Instant franchiseDueAt, Instant escalatedAt, Instant resolvedAt) {

    public static ComplaintResponse forCustomer(Complaint c) {
        return new ComplaintResponse(c.getId(), c.getCategory(), c.getMessage(), c.getStatus(), null, null, null, null, c.getResolution(),
                c.getCreatedAt(), null, c.getEscalatedAt(), c.getResolvedAt());
    }

    public static ComplaintResponse forStaff(Complaint c, String customerName) {
        return new ComplaintResponse(c.getId(), c.getCategory(), c.getMessage(), c.getStatus(), c.getAgentUserId(), c.getFranchiseId(),
                c.getCustomerUserId(), customerName, c.getResolution(), c.getCreatedAt(), c.getFranchiseDueAt(), c.getEscalatedAt(),
                c.getResolvedAt());
    }
}
