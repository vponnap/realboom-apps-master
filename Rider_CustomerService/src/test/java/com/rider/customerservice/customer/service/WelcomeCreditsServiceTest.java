package com.rider.customerservice.customer.service;


import com.rider.customerservice.shared.money.Money;
import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.customerservice.client.WalletRejectedException;
import com.rider.customerservice.client.WalletServiceClient;
import com.rider.customerservice.client.dto.WalletGrantRequest;
import com.rider.customerservice.config.WelcomeCreditsProperties;
import com.rider.customerservice.customer.entity.CustomerEntity;
import com.rider.customerservice.customer.repository.CustomerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A new customer gets their credits once, in their own organization, whatever happens to the wallet meanwhile. */
class WelcomeCreditsServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 31, 10, 0);

    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final WalletServiceClient wallet = mock(WalletServiceClient.class);
    private WelcomeCreditsService service;

    @BeforeEach
    void setUp() {
        service = new WelcomeCreditsService(customers, wallet, new WelcomeCreditsProperties(),
                Clock.fixed(Instant.parse("2026-10-31T10:00:00Z"), ZoneOffset.UTC));
    }

    private static CustomerEntity customer(String id, String tenantId) {
        return CustomerEntity.builder().id(id).tenantId(tenantId).build();
    }

    private void pending(CustomerEntity... found) {
        when(customers.findAwaitingWelcomeCredits(50)).thenReturn(List.of(found));
    }

    @Test
    void grantsAThousandCreditsInTheCustomersOwnOrganizationAndRecordsIt() {
        pending(customer("c1", "org-a"), customer("c2", "org-b"));

        service.grantPending();

        verify(wallet).grant("org-a", new WalletGrantRequest("c1", "BESTRIDE_RIDER_APP", Money.of(new java.math.BigDecimal("1000"), "INR"),
                "Welcome credits for a new customer", "WELCOME_CREDITS", "c1"), "welcome-credits:c1");
        verify(wallet).grant(eq("org-b"), any(), eq("welcome-credits:c2"));
        verify(customers).markWelcomeCreditsGranted("c1", NOW);
        verify(customers).markWelcomeCreditsGranted("c2", NOW);
    }

    @Test
    void aRefusedGrantStaysWaitingAndTheNextCustomerStillGetsTheirs() {
        pending(customer("c1", "org-a"), customer("c2", "org-a"));
        doThrow(new WalletRejectedException("APP_NOT_ENABLED", "no")).when(wallet).grant(any(), any(), eq("welcome-credits:c1"));

        service.grantPending();

        verify(customers, never()).markWelcomeCreditsGranted(eq("c1"), any());
        verify(customers).markWelcomeCreditsGranted("c2", NOW);
    }

    @Test
    void aKeyUsedWithAnotherAmountMeansTheCreditsWereAlreadyGiven() {
        pending(customer("c1", "org-a"));
        doThrow(new WalletRejectedException("IDEMPOTENCY_CONFLICT", "no")).when(wallet).grant(any(), any(), any());

        service.grantPending();

        verify(customers).markWelcomeCreditsGranted("c1", NOW);
    }

    @Test
    void aWalletOutageLeavesEveryoneWaitingAndEndsTheRun() {
        pending(customer("c1", "org-a"), customer("c2", "org-a"));
        doThrow(new DownstreamUnavailableException("wallet-service", DownstreamUnavailableException.Reason.TIMEOUT, null))
                .when(wallet).grant(any(), any(), any());

        service.grantPending();

        verify(wallet, never()).grant(any(), any(), eq("welcome-credits:c2"));
        verify(customers, never()).markWelcomeCreditsGranted(any(), any());
    }
}
