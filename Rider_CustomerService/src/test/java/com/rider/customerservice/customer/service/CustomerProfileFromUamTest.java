package com.rider.customerservice.customer.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.customerservice.client.DmsServiceClient;
import com.rider.customerservice.client.WalletServiceClient;
import com.rider.customerservice.client.RideServiceClient;
import com.rider.customerservice.client.UamServiceClient;
import com.rider.customerservice.customer.dto.CustomerProfileResponse;
import com.rider.customerservice.customer.entity.CustomerEntity;
import com.rider.customerservice.customer.repository.CustomerRepository;
import com.rider.customerservice.customer.repository.SearchHistoryRepository;
import com.rider.customerservice.customer.repository.TrustedContactAlertRepository;
import com.rider.customerservice.rating.repository.DriverRatingFeedbackRepository;
import com.rider.customerservice.shared.exception.NotFoundException;
import com.rider.customerservice.support.repository.SupportTicketRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * A customer with a Rider_UAM login but no profile row (profile creation after account setup
 * failed or never ran) gets one built from their own UAM account on first read, instead of a 404.
 */
class CustomerProfileFromUamTest {

    private static final String CUSTOMER_ID = "99447c5c-183c-4b1d-a95f-a979d1085adf";
    private static final String AUTH = "Bearer test-token";

    private final CustomerRepository customerRepository = mock(CustomerRepository.class);
    private final UamServiceClient uamServiceClient = mock(UamServiceClient.class);
    private final CustomerService customerService = new CustomerService(
            customerRepository, mock(SearchHistoryRepository.class), new ObjectMapper(),
            mock(DmsServiceClient.class), mock(RideServiceClient.class), mock(WalletServiceClient.class),
            uamServiceClient, mock(TrustedContactAlertRepository.class),
            mock(DriverRatingFeedbackRepository.class), mock(SupportTicketRepository.class), new org.springframework.transaction.support.TransactionTemplate(org.mockito.Mockito.mock(org.springframework.transaction.PlatformTransactionManager.class)), org.mockito.Mockito.mock(com.rider.customerservice.client.FranchiseServiceClient.class));

    @Test
    void existingProfileIsReturnedWithoutCallingUam() {
        CustomerEntity existing = CustomerEntity.builder().id(CUSTOMER_ID).name("Asha").build();
        when(customerRepository.findById(CUSTOMER_ID)).thenReturn(Optional.of(existing));

        CustomerProfileResponse response = customerService.getProfile(CUSTOMER_ID, AUTH, null);

        assertEquals("Asha", response.name());
        verify(uamServiceClient, never()).fetchMyAccount(any());
    }

    @Test
    void missingProfileIsCreatedFromTheUamAccount() {
        when(customerRepository.findById(CUSTOMER_ID)).thenReturn(Optional.empty());
        when(uamServiceClient.fetchMyAccount(AUTH)).thenReturn(Optional.of(
                new UamServiceClient.UamAccount("Rajasekhara Reddy", "raj@example.com", "6281298823")));

        CustomerProfileResponse response = customerService.getProfile(CUSTOMER_ID, AUTH, null);

        assertEquals("Rajasekhara Reddy", response.name());
        assertEquals("raj@example.com", response.email());
        assertEquals("+916281298823", response.phoneNumber());
        ArgumentCaptor<CustomerEntity> saved = ArgumentCaptor.forClass(CustomerEntity.class);
        verify(customerRepository).save(saved.capture());
        assertEquals(CUSTOMER_ID, saved.getValue().getId());
    }

    @Test
    void missingProfileWithNoReadableAccountStillReportsNotFound() {
        when(customerRepository.findById(CUSTOMER_ID)).thenReturn(Optional.empty());
        when(uamServiceClient.fetchMyAccount(AUTH)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> customerService.getProfile(CUSTOMER_ID, AUTH, null));
        verify(customerRepository, never()).save(any());
    }

    @Test
    void missingProfileIsCreatedFromTheTokenWhenUamCannotBeReached() {
        when(customerRepository.findById(CUSTOMER_ID)).thenReturn(Optional.empty());
        when(uamServiceClient.fetchMyAccount(AUTH)).thenReturn(Optional.empty());
        UamServiceClient.UamAccount fromToken = new UamServiceClient.UamAccount("Nagi Reddy", "nagi@example.com", "9705154914");

        CustomerProfileResponse response = customerService.getProfile(CUSTOMER_ID, AUTH, fromToken);

        assertEquals("Nagi Reddy", response.name());
        assertEquals("nagi@example.com", response.email());
        assertEquals("+919705154914", response.phoneNumber());
        verify(customerRepository).save(any());
    }

    @Test
    void aPhoneAlreadyHeldByAnotherProfileDoesNotFailTheRead() {
        when(customerRepository.findById(CUSTOMER_ID)).thenReturn(Optional.empty());
        when(uamServiceClient.fetchMyAccount(AUTH)).thenReturn(Optional.of(
                new UamServiceClient.UamAccount("Nagi Reddy", "nagi@example.com", "6281298823")));
        // first insert violates the unique phone constraint, the retry without the phone succeeds
        when(customerRepository.save(any(CustomerEntity.class)))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("uk_customers_phone_number"))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CustomerProfileResponse response = customerService.getProfile(CUSTOMER_ID, AUTH, null);

        assertEquals("Nagi Reddy", response.name());
        assertEquals("", response.phoneNumber());
        verify(customerRepository, org.mockito.Mockito.times(2)).save(any(CustomerEntity.class));
    }

    @Test
    void aConcurrentFirstReadThatAlreadyCreatedTheRowIsReturnedInstead() {
        CustomerEntity created = CustomerEntity.builder().id(CUSTOMER_ID).name("Created By Other Request").build();
        when(customerRepository.findById(CUSTOMER_ID)).thenReturn(Optional.empty(), Optional.of(created));
        when(uamServiceClient.fetchMyAccount(AUTH)).thenReturn(Optional.of(
                new UamServiceClient.UamAccount("Nagi Reddy", null, null)));
        when(customerRepository.save(any(CustomerEntity.class)))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("pk"));

        CustomerProfileResponse response = customerService.getProfile(CUSTOMER_ID, AUTH, null);

        assertEquals("Created By Other Request", response.name());
        verify(customerRepository, org.mockito.Mockito.times(1)).save(any(CustomerEntity.class));
    }

    @Test
    void uamDetailsWinOverTheTokenAndTokenFillsTheGaps() {
        when(customerRepository.findById(CUSTOMER_ID)).thenReturn(Optional.empty());
        when(uamServiceClient.fetchMyAccount(AUTH)).thenReturn(Optional.of(
                new UamServiceClient.UamAccount("Full Name From Uam", null, "6281298823")));
        UamServiceClient.UamAccount fromToken = new UamServiceClient.UamAccount("Token Name", "token@example.com", null);

        CustomerProfileResponse response = customerService.getProfile(CUSTOMER_ID, AUTH, fromToken);

        assertEquals("Full Name From Uam", response.name());
        assertEquals("token@example.com", response.email());
        assertEquals("+916281298823", response.phoneNumber());
    }
}
