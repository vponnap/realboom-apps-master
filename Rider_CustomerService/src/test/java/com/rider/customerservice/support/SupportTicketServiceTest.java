package com.rider.customerservice.support;

import com.rider.customerservice.security.AuthPrincipal;
import com.rider.customerservice.shared.exception.CustomerServiceException;
import com.rider.customerservice.shared.exception.NotFoundException;
import com.rider.customerservice.support.dto.CreateSupportTicketRequest;
import com.rider.customerservice.support.dto.SupportTicketResponse;
import com.rider.customerservice.support.entity.SupportTicketEntity;
import com.rider.customerservice.support.repository.SupportTicketRepository;
import com.rider.customerservice.support.service.SupportTicketService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SupportTicketServiceTest {

    private SupportTicketRepository repo;
    private SupportTicketService service;

    @BeforeEach
    void setUp() {
        repo = mock(SupportTicketRepository.class);
        service = new SupportTicketService(repo);
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createTicket_trimsTextOpensTicketAndStampsTenant() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new AuthPrincipal("u", "CUSTOMER", "org-a"), null, List.of()));
        SupportTicketResponse r = service.createTicket(new CreateSupportTicketRequest("c1", "  Lost item ", " body ", "r1"));
        ArgumentCaptor<SupportTicketEntity> cap = ArgumentCaptor.forClass(SupportTicketEntity.class);
        verify(repo).save(cap.capture());
        assertEquals("org-a", cap.getValue().getTenantId());
        assertEquals("Lost item", r.subject());
        assertEquals("body", r.message());
        assertEquals("OPEN", r.status());
        assertEquals("c1", r.customerId());
    }

    @Test
    void createTicket_blankSubjectOrMessageIsRejected() {
        assertThrows(CustomerServiceException.class, () -> service.createTicket(new CreateSupportTicketRequest("c", " ", "m", null)));
        assertThrows(CustomerServiceException.class, () -> service.createTicket(new CreateSupportTicketRequest("c", "s", " ", null)));
        verify(repo, never()).save(any());
    }

    @Test
    void getTicket_foundAndMissing() {
        SupportTicketEntity t = SupportTicketEntity.builder().id("t1").userId("c1").subject("s").status("OPEN").build();
        when(repo.findById("t1")).thenReturn(Optional.of(t));
        when(repo.findById("t2")).thenReturn(Optional.empty());
        SupportTicketResponse r = service.getTicket("t1");
        assertEquals("s", r.subject());
        assertNull(r.createdAt());
        assertThrows(NotFoundException.class, () -> service.getTicket("t2"));
    }

    @Test
    void getTicketsForCustomer_mapsTimestamps() {
        LocalDateTime at = LocalDateTime.of(2026, 1, 1, 8, 0);
        when(repo.findTop50ByUserIdOrderByCreatedAtDesc("c1")).thenReturn(
                List.of(SupportTicketEntity.builder().id("t").userId("c1").createdAt(at).updatedAt(at).build()));
        SupportTicketResponse r = service.getTicketsForCustomer("c1").get(0);
        assertEquals(at.toString(), r.createdAt());
        assertEquals(at.toString(), r.updatedAt());
    }

    @Test
    void updateStatus_normalisesValidatesAndHandlesMissingTicket() {
        SupportTicketEntity t = SupportTicketEntity.builder().id("t1").status("OPEN").build();
        when(repo.findById("t1")).thenReturn(Optional.of(t));
        assertEquals("RESOLVED", service.updateStatus("t1", " resolved ").status());
        assertThrows(CustomerServiceException.class, () -> service.updateStatus("t1", "bogus"));
        assertThrows(CustomerServiceException.class, () -> service.updateStatus("t1", null));
        when(repo.findById("nope")).thenReturn(Optional.empty());
        assertThrows(NotFoundException.class, () -> service.updateStatus("nope", "CLOSED"));
    }
}
