package com.rider.admin.support.service;

import com.rider.admin.shared.enums.SupportTicketStatus;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.support.model.SupportTicket;
import com.rider.admin.support.repository.SupportTicketRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/** Test double of the ticket store with the same filter semantics as DocumentSupportTicketRepository. */
final class InMemorySupportTicketRepository implements SupportTicketRepository {

    final Map<String, SupportTicket> rows = new LinkedHashMap<>();
    int saves;

    @Override
    public SupportTicket save(SupportTicket ticket) {
        if (ticket.getId() == null) {
            ticket.setId(UUID.randomUUID().toString());
        }
        rows.put(ticket.getId(), ticket);
        saves++;
        return ticket;
    }

    @Override
    public Optional<SupportTicket> findById(String id) {
        return Optional.ofNullable(rows.get(id));
    }

    @Override
    public SupportTicket findByIdOrThrow(String id) {
        return findById(id).orElseThrow(() -> riderException.notFound("SupportTicket"));
    }

    @Override
    public Optional<SupportTicket> findByReference(String ref) {
        return rows.values().stream().filter(t -> ref.equals(t.getTicketReference())).findFirst();
    }

    @Override
    public Page<SupportTicket> findAll(SupportTicketStatus status, String assignedTo, String tenantId, Pageable pageable) {
        return page(t -> (status == null || status == t.getStatus())
                && (assignedTo == null || assignedTo.equals(t.getAssignedTo()))
                && com.rider.admin.shared.security.TenantAccess.allows(tenantId, t.getTenantId()), pageable);
    }

    @Override
    public Page<SupportTicket> findByRequester(String tenantId, String requesterId, Pageable pageable) {
        return page(t -> Objects.equals(tenantId, t.getTenantId()) && Objects.equals(requesterId, t.getRequesterId()), pageable);
    }

    private Page<SupportTicket> page(Predicate<SupportTicket> filter, Pageable pageable) {
        List<SupportTicket> all = rows.values().stream().filter(filter)
                .sorted(Comparator.comparing(SupportTicket::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        int from = (int) Math.min(all.size(), pageable.getOffset());
        int to = Math.min(all.size(), from + pageable.getPageSize());
        return new PageImpl<>(all.subList(from, to), pageable, all.size());
    }
}
