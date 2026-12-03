package com.rider.customerservice.support;

import com.rider.customerservice.security.AuthPrincipal;
import com.rider.customerservice.support.controller.SupportController;
import com.rider.customerservice.support.dto.CreateSupportTicketRequest;
import com.rider.customerservice.support.service.SupportTicketService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * The deprecated ticket API no longer trusts the customerId sent by the caller: it must be the caller's own (token
 * subject), for filing and for listing.
 */
@SuppressWarnings("removal")
class SupportControllerOwnershipTest {

    private final SupportTicketService service = mock(SupportTicketService.class);
    private final SupportController controller = new SupportController(service);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private static void authenticateAs(String userId) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new AuthPrincipal(userId, "CUSTOMER"), null, List.of()));
    }

    @Test
    void ticketForAnotherCustomerIsRefused() {
        authenticateAs("someone-else");
        assertThatThrownBy(() -> controller.createTicket(new CreateSupportTicketRequest("cust-1", "s", "m", null)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> controller.getTicketsByCustomer("cust-1")).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(service);
    }

    @Test
    void ownTicketsWorkAsBefore() {
        authenticateAs("cust-1");
        controller.createTicket(new CreateSupportTicketRequest("cust-1", "s", "m", null));
        controller.getTicketsByCustomer("cust-1");
        verify(service).createTicket(any());
        verify(service).getTicketsForCustomer("cust-1");
    }

    @Test
    void unauthenticatedCallerIsRefused() {
        assertThatThrownBy(() -> controller.getTicketsByCustomer("cust-1")).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(service);
    }
}
