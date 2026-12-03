package com.rider.customerservice.customer.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.customerservice.client.DmsServiceClient;
import com.rider.customerservice.client.WalletServiceClient;
import com.rider.customerservice.client.RideServiceClient;
import com.rider.customerservice.client.UamServiceClient;
import com.rider.customerservice.customer.dto.DeleteAccountRequest;
import com.rider.customerservice.customer.entity.CustomerEntity;
import com.rider.customerservice.customer.repository.CustomerRepository;
import com.rider.customerservice.customer.repository.SearchHistoryRepository;
import com.rider.customerservice.customer.repository.TrustedContactAlertRepository;
import com.rider.customerservice.rating.repository.DriverRatingFeedbackRepository;
import com.rider.customerservice.shared.exception.AccountDeletionBlockedException;
import com.rider.customerservice.shared.exception.CustomerServiceException;
import com.rider.customerservice.support.repository.SupportTicketRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Focused tests for CustomerService#deleteAccount's account-deletion safety guards — the
 * active-ride check (RideServiceClient) and the non-zero-wallet-balance check
 * (WalletServiceClient), added to close the gap the monolith enforced but this microservice
 * port originally could not (see the method's javadoc). Constructs CustomerService directly
 * with mocked collaborators, mirroring RideServiceDriverSummaryTest's style in
 * Rider_RideService.
 * <p>
 * Covers: blocks on an active ride, blocks on a non-zero wallet balance, proceeds when both
 * checks pass, and blocks (fail-closed) when either dependency call throws.
 */
class CustomerServiceDeleteAccountTest {

    private static final String CUSTOMER_ID = "cust-1";
    private static final String PHONE = "9876543210";

    private CustomerRepository customerRepository;
    private SearchHistoryRepository searchHistoryRepository;
    private DmsServiceClient dmsServiceClient;
    private RideServiceClient rideServiceClient;
    private WalletServiceClient walletServiceClient;
    private TrustedContactAlertRepository trustedContactAlertRepository;
    private DriverRatingFeedbackRepository driverRatingFeedbackRepository;
    private SupportTicketRepository supportTicketRepository;
    private CustomerService customerService;
    private final org.springframework.transaction.PlatformTransactionManager transactionManager =
            mock(org.springframework.transaction.PlatformTransactionManager.class);

    private com.rider.customerservice.client.FranchiseServiceClient franchiseServiceClient;

    @BeforeEach
    void setUp() {
        customerRepository = mock(CustomerRepository.class);
        searchHistoryRepository = mock(SearchHistoryRepository.class);
        dmsServiceClient = mock(DmsServiceClient.class);
        rideServiceClient = mock(RideServiceClient.class);
        walletServiceClient = mock(WalletServiceClient.class);
        trustedContactAlertRepository = mock(TrustedContactAlertRepository.class);
        driverRatingFeedbackRepository = mock(DriverRatingFeedbackRepository.class);
        supportTicketRepository = mock(SupportTicketRepository.class);
        franchiseServiceClient = mock(com.rider.customerservice.client.FranchiseServiceClient.class);

        customerService = new CustomerService(
                customerRepository,
                searchHistoryRepository,
                new ObjectMapper(),
                dmsServiceClient,
                rideServiceClient,
                walletServiceClient,
                mock(UamServiceClient.class),
                trustedContactAlertRepository,
                driverRatingFeedbackRepository,
                supportTicketRepository,
                new org.springframework.transaction.support.TransactionTemplate(transactionManager),
                franchiseServiceClient);

        CustomerEntity customer = CustomerEntity.builder()
                .id(CUSTOMER_ID)
                .phoneNumber(PHONE)
                .build();
        when(customerRepository.findById(CUSTOMER_ID)).thenReturn(Optional.of(customer));
    }

    private DeleteAccountRequest validRequest() {
        return new DeleteAccountRequest(PHONE, "no longer needed");
    }

    @Test
    void deleteAccount_activeRideExists_blocksDeletion() {
        when(rideServiceClient.hasActiveRide(CUSTOMER_ID)).thenReturn(true);

        AccountDeletionBlockedException ex = assertThrows(AccountDeletionBlockedException.class,
                () -> customerService.deleteAccount(CUSTOMER_ID, validRequest()));
        assertTrue(ex.getMessage().toLowerCase().contains("ride"));

        verify(walletServiceClient, never()).getBalance(anyString());
        verify(customerRepository, never()).delete(any());
    }

    @Test
    void deleteAccount_nonZeroWalletBalance_blocksDeletion() {
        when(rideServiceClient.hasActiveRide(CUSTOMER_ID)).thenReturn(false);
        when(walletServiceClient.getBalance(CUSTOMER_ID)).thenReturn(new BigDecimal("125.50"));

        AccountDeletionBlockedException ex = assertThrows(AccountDeletionBlockedException.class,
                () -> customerService.deleteAccount(CUSTOMER_ID, validRequest()));
        assertTrue(ex.getMessage().toLowerCase().contains("balance"));

        verify(customerRepository, never()).delete(any());
    }

    @Test
    void deleteAccount_noActiveRideAndZeroBalance_proceedsWithDeletion() {
        when(rideServiceClient.hasActiveRide(CUSTOMER_ID)).thenReturn(false);
        when(walletServiceClient.getBalance(CUSTOMER_ID)).thenReturn(BigDecimal.ZERO);

        assertDoesNotThrow(() -> customerService.deleteAccount(CUSTOMER_ID, validRequest()));

        verify(searchHistoryRepository).deleteByUserId(CUSTOMER_ID);
        verify(trustedContactAlertRepository).deleteByCustomerId(CUSTOMER_ID);
        verify(supportTicketRepository).deleteByUserId(CUSTOMER_ID);
        verify(driverRatingFeedbackRepository).deleteByCustomerId(CUSTOMER_ID);
        verify(customerRepository).delete(any(CustomerEntity.class));
        verify(franchiseServiceClient).eraseDemandVotes(CUSTOMER_ID);
    }

    @Test
    void deleteAccount_detachesTheDemandVotesBeforeDeleting_andStopsWhenThatFails() {
        when(rideServiceClient.hasActiveRide(CUSTOMER_ID)).thenReturn(false);
        when(walletServiceClient.getBalance(CUSTOMER_ID)).thenReturn(BigDecimal.ZERO);
        org.mockito.Mockito.doThrow(new com.railcab.resilient.DownstreamUnavailableException("franchise-service",
                com.railcab.resilient.DownstreamUnavailableException.Reason.TIMEOUT, null))
                .when(franchiseServiceClient).eraseDemandVotes(CUSTOMER_ID);

        AccountDeletionBlockedException blocked = assertThrows(AccountDeletionBlockedException.class,
                () -> customerService.deleteAccount(CUSTOMER_ID, validRequest()));

        org.assertj.core.api.Assertions.assertThat(blocked.getMessage()).contains("requests for service");
        verify(customerRepository, never()).delete(any(CustomerEntity.class));
        verify(searchHistoryRepository, never()).deleteByUserId(anyString());
    }

    @Test
    void deleteAccount_blockedByARide_neverTouchesTheDemandVotes() {
        when(rideServiceClient.hasActiveRide(CUSTOMER_ID)).thenReturn(true);

        assertThrows(AccountDeletionBlockedException.class, () -> customerService.deleteAccount(CUSTOMER_ID, validRequest()));

        verify(franchiseServiceClient, never()).eraseDemandVotes(anyString());
    }

    @Test
    void deleteAccount_rideServiceUnreachable_blocksDeletionFailClosed() {
        when(rideServiceClient.hasActiveRide(CUSTOMER_ID))
                .thenThrow(new RideServiceClient.RideServiceIntegrationException("Unable to reach the ride service"));

        assertThrows(AccountDeletionBlockedException.class,
                () -> customerService.deleteAccount(CUSTOMER_ID, validRequest()));

        verify(walletServiceClient, never()).getBalance(anyString());
        verify(customerRepository, never()).delete(any());
    }

    @Test
    void deleteAccount_rideServiceCircuitOpen_blocksDeletionFailClosed() {
        when(rideServiceClient.hasActiveRide(CUSTOMER_ID)).thenThrow(new com.railcab.resilient.DownstreamUnavailableException(
                "ride-service", com.railcab.resilient.DownstreamUnavailableException.Reason.CIRCUIT_OPEN, null));

        assertThrows(AccountDeletionBlockedException.class,
                () -> customerService.deleteAccount(CUSTOMER_ID, validRequest()));

        verify(walletServiceClient, never()).getBalance(anyString());
        verify(customerRepository, never()).delete(any());
    }

    @Test
    void deleteAccount_paymentServiceUnreachable_blocksDeletionFailClosed() {
        when(rideServiceClient.hasActiveRide(CUSTOMER_ID)).thenReturn(false);
        when(walletServiceClient.getBalance(CUSTOMER_ID))
                .thenThrow(new com.railcab.resilient.DownstreamUnavailableException("wallet-service", com.railcab.resilient.DownstreamUnavailableException.Reason.TIMEOUT, new RuntimeException("down")));

        assertThrows(AccountDeletionBlockedException.class,
                () -> customerService.deleteAccount(CUSTOMER_ID, validRequest()));

        verify(customerRepository, never()).delete(any());
    }

    @Test
    void deleteAccount_phoneMismatch_rejectsBeforeCallingEitherClient() {
        DeleteAccountRequest badRequest = new DeleteAccountRequest("0000000000", null);

        assertThrows(CustomerServiceException.class,
                () -> customerService.deleteAccount(CUSTOMER_ID, badRequest));

        verifyNoInteractions(rideServiceClient, walletServiceClient);
        verify(customerRepository, never()).delete(any());
    }

    @Test
    void deleteAccount_remoteChecksRunBeforeTheTransaction_andTheDeletesRunInsideIt() {
        when(rideServiceClient.hasActiveRide(CUSTOMER_ID)).thenReturn(false);
        when(walletServiceClient.getBalance(CUSTOMER_ID)).thenReturn(BigDecimal.ZERO);

        customerService.deleteAccount(CUSTOMER_ID, validRequest());

        org.mockito.InOrder order = org.mockito.Mockito.inOrder(rideServiceClient, walletServiceClient,
                transactionManager, searchHistoryRepository, customerRepository);
        order.verify(rideServiceClient).hasActiveRide(CUSTOMER_ID);
        order.verify(walletServiceClient).getBalance(CUSTOMER_ID);
        order.verify(transactionManager).getTransaction(any());
        order.verify(searchHistoryRepository).deleteByUserId(CUSTOMER_ID);
        order.verify(customerRepository).delete(any());
        order.verify(transactionManager).commit(any());
    }

    @Test
    void deleteAccount_blockedByAFailedCheck_neverOpensATransaction() {
        when(rideServiceClient.hasActiveRide(CUSTOMER_ID)).thenThrow(new IllegalStateException("ride down"));

        assertThrows(AccountDeletionBlockedException.class,
                () -> customerService.deleteAccount(CUSTOMER_ID, validRequest()));

        verify(transactionManager, never()).getTransaction(any());
    }
}
