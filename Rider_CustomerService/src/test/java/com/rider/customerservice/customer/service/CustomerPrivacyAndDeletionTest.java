package com.rider.customerservice.customer.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.customerservice.client.DmsServiceClient;
import com.rider.customerservice.client.WalletServiceClient;
import com.rider.customerservice.client.RideServiceClient;
import com.rider.customerservice.client.UamServiceClient;
import com.rider.customerservice.customer.dto.CustomerProfileResponse;
import com.rider.customerservice.customer.dto.DeleteAccountRequest;
import com.rider.customerservice.customer.dto.PrivacyPreferencesRequest;
import com.rider.customerservice.customer.entity.CustomerEntity;
import com.rider.customerservice.customer.repository.CustomerRepository;
import com.rider.customerservice.customer.repository.SearchHistoryRepository;
import com.rider.customerservice.customer.repository.TrustedContactAlertRepository;
import com.rider.customerservice.rating.repository.DriverRatingFeedbackRepository;
import com.rider.customerservice.shared.exception.CustomerServiceException;
import com.rider.customerservice.shared.exception.NotFoundException;
import com.rider.customerservice.support.repository.SupportTicketRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Focused tests for the two gap-fulfilment endpoints: privacy-preferences partial update
 * and account deletion (phone-confirmation + hard delete), ported from Rider_BookingsAPI's
 * CustomerController#updatePrivacyPreferences / #deleteAccount. See CustomerService javadoc
 * on both methods for exactly what was and wasn't ported.
 */
class CustomerPrivacyAndDeletionTest {

    private final CustomerRepository customerRepository = mock(CustomerRepository.class);
    private final SearchHistoryRepository searchHistoryRepository = mock(SearchHistoryRepository.class);
    private final DmsServiceClient dmsServiceClient = mock(DmsServiceClient.class);
    private final RideServiceClient rideServiceClient = mock(RideServiceClient.class);
    private final WalletServiceClient walletServiceClient = mock(WalletServiceClient.class);
    private final TrustedContactAlertRepository trustedContactAlertRepository = mock(TrustedContactAlertRepository.class);
    private final DriverRatingFeedbackRepository driverRatingFeedbackRepository = mock(DriverRatingFeedbackRepository.class);
    private final SupportTicketRepository supportTicketRepository = mock(SupportTicketRepository.class);
    private final CustomerService customerService = new CustomerService(
            customerRepository, searchHistoryRepository, new ObjectMapper(), dmsServiceClient,
            rideServiceClient, walletServiceClient, mock(UamServiceClient.class),
            trustedContactAlertRepository, driverRatingFeedbackRepository, supportTicketRepository, new org.springframework.transaction.support.TransactionTemplate(org.mockito.Mockito.mock(org.springframework.transaction.PlatformTransactionManager.class)), org.mockito.Mockito.mock(com.rider.customerservice.client.FranchiseServiceClient.class));

    @Test
    void privacyPreferencesPartialUpdateOnlyChangesFieldsProvided() {
        CustomerEntity customer = CustomerEntity.builder()
                .id("cust-1")
                .loginAlerts(true)
                .personalizedOffers(true)
                .usageAnalytics(false)
                .locationHistory(true)
                .build();
        when(customerRepository.findById("cust-1")).thenReturn(Optional.of(customer));

        // Only flip usageAnalytics and locationHistory — loginAlerts/personalizedOffers omitted (null).
        CustomerProfileResponse response = customerService.updatePrivacyPreferences(
                "cust-1", new PrivacyPreferencesRequest(null, null, true, false));

        assertThat(response.loginAlerts()).isTrue();          // unchanged
        assertThat(response.personalizedOffers()).isTrue();   // unchanged
        assertThat(response.usageAnalytics()).isTrue();       // changed
        assertThat(response.locationHistory()).isFalse();     // changed
        verify(customerRepository).save(customer);
    }

    @Test
    void privacyPreferencesUpdateThrowsNotFoundForUnknownCustomer() {
        when(customerRepository.findById("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> customerService.updatePrivacyPreferences(
                "ghost", new PrivacyPreferencesRequest(true, null, null, null)))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void accountDeletionSucceedsWhenPhoneNumberMatchesAndCascadesOwnedTables() {
        CustomerEntity customer = CustomerEntity.builder()
                .id("cust-1")
                .phoneNumber("+91-9876543210")
                .build();
        when(customerRepository.findById("cust-1")).thenReturn(Optional.of(customer));
        when(walletServiceClient.getBalance("cust-1")).thenReturn(java.math.BigDecimal.ZERO);

        customerService.deleteAccount("cust-1", new DeleteAccountRequest("9876543210", "no longer riding"));

        verify(searchHistoryRepository).deleteByUserId("cust-1");
        verify(trustedContactAlertRepository).deleteByCustomerId("cust-1");
        verify(supportTicketRepository).deleteByUserId("cust-1");
        verify(driverRatingFeedbackRepository).deleteByCustomerId("cust-1");
        verify(customerRepository).delete(customer);
    }

    @Test
    void accountDeletionFailsClearlyWhenPhoneNumberDoesNotMatch() {
        CustomerEntity customer = CustomerEntity.builder()
                .id("cust-1")
                .phoneNumber("+91-9876543210")
                .build();
        when(customerRepository.findById("cust-1")).thenReturn(Optional.of(customer));

        assertThatThrownBy(() -> customerService.deleteAccount(
                "cust-1", new DeleteAccountRequest("0000000000", null)))
                .isInstanceOf(CustomerServiceException.class)
                .hasMessageContaining("does not match this account");

        verify(customerRepository, never()).delete(customer);
        verify(searchHistoryRepository, never()).deleteByUserId("cust-1");
    }

    @Test
    void accountDeletionThrowsNotFoundForUnknownCustomer() {
        when(customerRepository.findById("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> customerService.deleteAccount(
                "ghost", new DeleteAccountRequest("9876543210", null)))
                .isInstanceOf(NotFoundException.class);
    }
}
