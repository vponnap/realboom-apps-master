package com.rider.admin.support.repository;

import com.rider.admin.shared.enums.SupportTicketStatus;
import com.rider.admin.shared.persistence.DocQuery;
import com.rider.admin.shared.persistence.DocumentStore;
import com.rider.admin.support.model.SupportTicket;
import com.rider.admin.support.repository.document.DocumentSupportTicketRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The filters the ticket adapter hands to the document store (same for Mongo and Postgres). */
class DocumentSupportTicketRepositoryTest {

    private DocumentStore store;
    private DocumentSupportTicketRepository repo;

    @BeforeEach
    void setUp() {
        store = mock(DocumentStore.class);
        repo = new DocumentSupportTicketRepository(store);
        Page<SupportTicket> empty = new PageImpl<>(List.of());
        when(store.page(eq(SupportTicket.class), any(DocQuery.class), any(Pageable.class))).thenReturn(empty);
    }

    private DocQuery captured() {
        ArgumentCaptor<DocQuery> q = ArgumentCaptor.forClass(DocQuery.class);
        verify(store).page(eq(SupportTicket.class), q.capture(), any(Pageable.class));
        return q.getValue();
    }

    @Test
    void requesterQueryFiltersOnOrganizationAndRequester() {
        repo.findByRequester("org-a", "cust-1", PageRequest.of(0, 20));
        List<DocQuery.Clause> clauses = captured().clauses();
        assertThat(clauses).extracting(DocQuery.Clause::field).containsExactly("tenantId", "requesterId");
        assertThat(clauses).extracting(DocQuery.Clause::value).containsExactly("org-a", "cust-1");
        assertThat(clauses).extracting(DocQuery.Clause::op).containsOnly(DocQuery.Op.EQ);
    }

    @Test
    void staffQueryWithOrganizationAlsoKeepsTicketsStoredBeforeOrganizations() {
        repo.findAll(SupportTicketStatus.OPEN, "agent-1", "org-a", PageRequest.of(0, 20));
        List<DocQuery.Clause> clauses = captured().clauses();
        assertThat(clauses).hasSize(3);
        assertThat(clauses.get(0).field()).isEqualTo("status");
        assertThat(clauses.get(1).field()).isEqualTo("assignedTo");
        assertThat(clauses.get(2).field()).isEqualTo("tenantId");
        assertThat(clauses.get(2).value()).isEqualTo("org-a");
        assertThat(clauses.get(2).any()).isNull();
    }

    @Test
    void defaultOrganizationIncludesOnlyItsOwnAndUnownedTickets() {
        repo.findAll(null, null, "default", PageRequest.of(0, 20));
        List<DocQuery> groups = captured().clauses().get(0).any();
        assertThat(groups).hasSize(3);
        assertThat(groups.get(0).clauses().get(0).value()).isEqualTo("default");
        assertThat(groups.get(1).clauses().get(0).value()).isNull();
        assertThat(groups.get(2).clauses().get(0).value()).isEqualTo("");
    }

    @Test
    void aUserWithoutAnOrganizationSeesOnlyUnownedTickets() {
        repo.findAll(null, null, "", PageRequest.of(0, 20));
        List<DocQuery> groups = captured().clauses().get(0).any();
        assertThat(groups).hasSize(2);
        assertThat(groups.get(0).clauses().get(0).value()).isNull();
        assertThat(groups.get(1).clauses().get(0).value()).isEqualTo("");
    }

    @Test
    void staffQueryWithoutOrganizationHasNoFilter() {
        repo.findAll(null, null, null, PageRequest.of(0, 20));
        assertThat(captured().clauses()).isEmpty();
    }
}
