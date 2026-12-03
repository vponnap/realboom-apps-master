package com.rider.customerservice.support.service;

import com.rider.customerservice.security.TenantAccess;
import com.rider.customerservice.shared.exception.CustomerServiceException;
import com.rider.customerservice.shared.exception.NotFoundException;
import com.rider.customerservice.support.SupportConstants;
import com.rider.customerservice.support.dto.CreateSupportTicketRequest;
import com.rider.customerservice.support.dto.SupportTicketResponse;
import com.rider.customerservice.support.entity.SupportTicketEntity;
import com.rider.customerservice.support.repository.SupportTicketRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Support-ticket domain logic. createTicket/getTicketsForCustomer are ported from
 * Rider_BookingsAPI's support/controller/CustomerSupportController.java (subject/message
 * required + trim, status starts OPEN, top-50-by-created-desc listing). Adapted: the
 * monolith checked customerRepository.existsById(userId) inline in the controller before
 * creating a ticket — that cross-domain check is now the caller's job at the HTTP layer
 * (the customerId comes from a JWT-authenticated caller, so its existence is no longer
 * re-validated against the customer table here, avoiding a same-service coupling that
 * would otherwise force this service to synchronously look itself up).
 *
 * getTicket (by id) and updateStatus are NEW — the monolith never exposed either (no
 * single-ticket read, no status-transition endpoint at all; tickets were create+list only).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SupportTicketService {

    private final SupportTicketRepository supportTicketRepository;

    @Transactional
    public SupportTicketResponse createTicket(CreateSupportTicketRequest request) {
        if (request.subject().isBlank() || request.message().isBlank()) {
            throw new CustomerServiceException("Subject and message are required.");
        }
        LocalDateTime now = LocalDateTime.now();
        SupportTicketEntity ticket = SupportTicketEntity.builder()
                .id(UUID.randomUUID().toString())
                .userId(request.customerId())
                .subject(request.subject().trim())
                .message(request.message().trim())
                .rideId(request.rideId())
                .status(SupportConstants.STATUS_OPEN)
                .tenantId(TenantAccess.stamp())
                .createdAt(now)
                .updatedAt(now)
                .build();
        return toResponse(supportTicketRepository.save(ticket));
    }

    public SupportTicketResponse getTicket(String ticketId) {
        return supportTicketRepository.findById(ticketId)
                .map(this::toResponse)
                .orElseThrow(() -> new NotFoundException("Support ticket not found: " + ticketId));
    }

    /** Ported from CustomerSupportController#getTickets: top 50, most-recent first. */
    public List<SupportTicketResponse> getTicketsForCustomer(String customerId) {
        return supportTicketRepository.findTop50ByUserIdOrderByCreatedAtDesc(customerId).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public SupportTicketResponse updateStatus(String ticketId, String status) {
        String normalized = status == null ? "" : status.trim().toUpperCase();
        if (!SupportConstants.VALID_STATUSES.contains(normalized)) {
            throw new CustomerServiceException("status must be one of " + SupportConstants.VALID_STATUSES);
        }
        SupportTicketEntity ticket = supportTicketRepository.findById(ticketId)
                .orElseThrow(() -> new NotFoundException("Support ticket not found: " + ticketId));
        ticket.setStatus(normalized);
        ticket.setUpdatedAt(LocalDateTime.now());
        return toResponse(supportTicketRepository.save(ticket));
    }

    private SupportTicketResponse toResponse(SupportTicketEntity ticket) {
        return new SupportTicketResponse(
                ticket.getId(),
                ticket.getUserId(),
                ticket.getSubject(),
                ticket.getMessage(),
                ticket.getRideId(),
                ticket.getStatus(),
                ticket.getCreatedAt() != null ? ticket.getCreatedAt().toString() : null,
                ticket.getUpdatedAt() != null ? ticket.getUpdatedAt().toString() : null
        );
    }
}
