package com.rider.admin.support.repository;

import com.rider.admin.shared.enums.SupportTicketStatus;
import com.rider.admin.support.model.SupportTicket;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;

/**
 * Persistence port for support tickets. Database-agnostic; see {@code document.DocumentSupportTicketRepository}
 * for the backing implementation (Mongo or Postgres).
 */
public interface SupportTicketRepository {

    SupportTicket save(SupportTicket supportTicket);

    Optional<SupportTicket> findById(String id);

    SupportTicket findByIdOrThrow(String id);

    Optional<SupportTicket> findByReference(String ref);

    /**
     * Staff list. Only that organization's tickets are returned; default also sees legacy unowned tickets.
     * Null means unrestricted service/background work; an empty tenantId sees only unowned tickets.
     */
    Page<SupportTicket> findAll(SupportTicketStatus status, String assignedTo, String tenantId, Pageable pageable);

    /** One requester's own tickets in one organization. */
    Page<SupportTicket> findByRequester(String tenantId, String requesterId, Pageable pageable);
}
