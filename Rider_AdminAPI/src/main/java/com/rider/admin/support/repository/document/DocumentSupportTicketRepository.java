package com.rider.admin.support.repository.document;

import com.rider.admin.shared.enums.SupportTicketStatus;
import com.rider.admin.shared.persistence.DocQuery;
import com.rider.admin.shared.security.TenantAccess;
import com.rider.admin.shared.persistence.DocumentStore;
import com.rider.admin.shared.repository.DocumentBaseRepository;
import com.rider.admin.support.model.SupportTicket;
import com.rider.admin.support.repository.SupportTicketRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** DocumentStore-backed (Mongo or Postgres, per rider.admin.persistence.type) adapter for {@link SupportTicketRepository}. */
@Repository
public class DocumentSupportTicketRepository extends DocumentBaseRepository<SupportTicket> implements SupportTicketRepository {

    public DocumentSupportTicketRepository(DocumentStore store) {
        super(store);
    }

    @Override
    protected Class<SupportTicket> entityClass() {
        return SupportTicket.class;
    }

    @Override
    public Optional<SupportTicket> findByReference(String ref) {
        return findOne(DocQuery.where("ticketReference", ref));
    }

    @Override
    public Page<SupportTicket> findAll(SupportTicketStatus status, String assignedTo, String tenantId, Pageable pageable) {
        DocQuery query = DocQuery.all();
        if (status != null) query.eq("status", status);
        if (assignedTo != null) query.eq("assignedTo", assignedTo);
        TenantAccess.filter(query, tenantId);
        return findAll(query, pageable);
    }

    @Override
    public Page<SupportTicket> findByRequester(String tenantId, String requesterId, Pageable pageable) {
        return findAll(DocQuery.where("tenantId", tenantId).eq("requesterId", requesterId), pageable);
    }
}
