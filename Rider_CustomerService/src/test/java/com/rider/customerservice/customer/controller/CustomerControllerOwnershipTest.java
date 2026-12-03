package com.rider.customerservice.customer.controller;

import com.rider.customerservice.customer.dto.DeleteAccountRequest;
import com.rider.customerservice.customer.dto.PrivacyPreferencesRequest;
import com.rider.customerservice.customer.service.CustomerService;
import com.rider.customerservice.security.AuthPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Ownership-guard rejection tests for the two new endpoints: a caller may only act on their
 * own customerId (OwnershipGuard.requireSelf), same pattern already enforced on every other
 * endpoint in this controller. Verifies the service is never reached for a non-owner call.
 */
class CustomerControllerOwnershipTest {

    private final CustomerService customerService = mock(CustomerService.class);
    private final CustomerController controller = new CustomerController(
            customerService, mock(com.rider.customerservice.security.JwtService.class));

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(String userId) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new AuthPrincipal(userId, "CUSTOMER"), null, java.util.List.of()));
    }

    @Test
    void nonOwnerCannotCreateAProfileForAnotherId() {
        authenticateAs("someone-else");

        assertThatThrownBy(() -> controller.createCustomer(
                new com.rider.customerservice.customer.dto.CreateCustomerRequest("cust-1", "A", null, null, null)))
                .isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(customerService);
    }

    @Test
    void ownerCanCreateTheirOwnProfile() {
        authenticateAs("cust-1");

        controller.createCustomer(new com.rider.customerservice.customer.dto.CreateCustomerRequest("cust-1", "A", null, null, null));

        org.mockito.Mockito.verify(customerService).createCustomer(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void nonOwnerCannotUpdateAnotherCustomersPrivacyPreferences() {
        authenticateAs("someone-else");

        assertThatThrownBy(() -> controller.updatePrivacyPreferences(
                "cust-1", new PrivacyPreferencesRequest(true, null, null, null)))
                .isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(customerService);
    }

    @Test
    void nonOwnerCannotDeleteAnotherCustomersAccount() {
        authenticateAs("someone-else");

        assertThatThrownBy(() -> controller.deleteAccount(
                "cust-1", new DeleteAccountRequest("9876543210", null)))
                .isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(customerService);
    }
}
