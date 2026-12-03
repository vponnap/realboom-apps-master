package com.matrimonial.api.service.quality;

import com.matrimonial.api.config.ComplaintProperties;
import com.matrimonial.api.domain.Complaint;
import com.matrimonial.api.domain.ComplaintStatus;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.ComplaintActionRequest;
import com.matrimonial.api.dto.ComplaintResponse;
import com.matrimonial.api.dto.FileComplaintRequest;
import com.matrimonial.api.exception.ComplaintNotFoundException;
import com.matrimonial.api.exception.CustomerNotFoundException;
import com.matrimonial.api.exception.InvalidComplaintException;
import com.matrimonial.api.repository.ComplaintRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.engagement.CustomerAgentDirectory;
import com.matrimonial.api.service.franchise.FranchiseCustomerAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * A customer's complaint about their agent goes to the customer's franchise first; if the franchise resolves it, fine, if it passes it
 * on or does not act within the agreed time it goes to HQ. A customer the organization served itself (no franchise) goes straight to
 * HQ. A franchise person only reaches complaints of their own franchises; HQ reaches all of the organization.
 */
@Service
@RequiredArgsConstructor
public class ComplaintService {

    private final ComplaintRepository complaints;
    private final CustomerAgentDirectory directory;
    private final UserRepository users;
    private final ProfileRepository profiles;
    private final FranchiseCustomerAccess access;
    private final ComplaintProperties properties;
    private final Clock clock;

    public Complaint file(String tenantId, String customerUserId, FileComplaintRequest request) {
        User customer = users.findById(customerUserId).orElseThrow(CustomerNotFoundException::new);
        Instant now = clock.instant();
        String franchiseId = customer.getFranchiseId() == null || customer.getFranchiseId().isBlank() ? null : customer.getFranchiseId();
        Complaint.ComplaintBuilder builder = Complaint.builder()
                .tenantId(tenantId)
                .customerUserId(customerUserId)
                .agentUserId(directory.agentUserIdOf(customerUserId).orElse(null))
                .franchiseId(franchiseId)
                .category(request.category())
                .message(request.message().trim())
                .createdAt(now);
        if (franchiseId == null) {
            // Nobody below HQ to take it.
            builder.status(ComplaintStatus.ESCALATED).escalatedAt(now);
        } else {
            builder.status(ComplaintStatus.OPEN).franchiseDueAt(now.plus(Duration.ofHours(Math.max(properties.getFranchiseResponseHours(), 1))));
        }
        return complaints.save(builder.build());
    }

    public List<ComplaintResponse> mine(String customerUserId) {
        return complaints.findByCustomerUserId(customerUserId, properties.getListLimit()).stream().map(ComplaintResponse::forCustomer).toList();
    }

    /** The complaints that still need action, newest first: of the caller's franchises, or of the whole organization for HQ. */
    public List<ComplaintResponse> listForStaff(String tenantId) {
        return complaints.findForStaff(tenantId, access.callerFranchises(), ComplaintStatus.RESOLVED, properties.getListLimit()).stream()
                .map(c -> ComplaintResponse.forStaff(c, nameOf(c.getCustomerUserId()))).toList();
    }

    /** Resolves a complaint, or passes a franchise's complaint on to HQ. */
    public ComplaintResponse act(String tenantId, String actorUserId, String complaintId, ComplaintActionRequest request) {
        Complaint complaint = complaints.findById(complaintId)
                .filter(c -> java.util.Objects.equals(c.getTenantId(), tenantId))
                .filter(c -> access.callerFranchises().isEmpty() || (c.getFranchiseId() != null && access.allowsFranchise(c.getFranchiseId())))
                .orElseThrow(ComplaintNotFoundException::new);
        if (complaint.getStatus() == ComplaintStatus.RESOLVED) {
            throw new InvalidComplaintException();
        }
        Instant now = clock.instant();
        if (request.action() == ComplaintActionRequest.Action.RESOLVE) {
            if (request.resolution() == null || request.resolution().isBlank()) {
                throw new InvalidComplaintException();
            }
            complaint.setStatus(ComplaintStatus.RESOLVED);
            complaint.setResolution(request.resolution().trim());
            complaint.setResolvedByUserId(actorUserId);
            complaint.setResolvedAt(now);
        } else {
            // Only a franchise's open complaint is passed on; one already with HQ stays there.
            if (complaint.getStatus() != ComplaintStatus.OPEN) {
                throw new InvalidComplaintException();
            }
            complaint.setStatus(ComplaintStatus.ESCALATED);
            complaint.setEscalatedAt(now);
        }
        return ComplaintResponse.forStaff(complaints.save(complaint), nameOf(complaint.getCustomerUserId()));
    }

    private String nameOf(String customerUserId) {
        return profiles.findByUserId(customerUserId).map(Profile::getFullName).orElse(null);
    }
}
