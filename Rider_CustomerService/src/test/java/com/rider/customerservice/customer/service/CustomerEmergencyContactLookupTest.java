package com.rider.customerservice.customer.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.customerservice.client.DmsServiceClient;
import com.rider.customerservice.client.WalletServiceClient;
import com.rider.customerservice.client.RideServiceClient;
import com.rider.customerservice.client.UamServiceClient;
import com.rider.customerservice.customer.dto.EmergencyContactLookupResponse;
import com.rider.customerservice.customer.entity.CustomerEntity;
import com.rider.customerservice.customer.entity.EmergencyContactEmbeddable;
import com.rider.customerservice.customer.repository.CustomerRepository;
import com.rider.customerservice.customer.repository.SearchHistoryRepository;
import com.rider.customerservice.customer.repository.TrustedContactAlertRepository;
import com.rider.customerservice.rating.repository.DriverRatingFeedbackRepository;
import com.rider.customerservice.shared.exception.NotFoundException;
import com.rider.customerservice.support.repository.SupportTicketRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The internal emergency-contact lookup used by the SOS flow: found, no contact, unknown customer. */
class CustomerEmergencyContactLookupTest {

    private final CustomerRepository customerRepository = mock(CustomerRepository.class);
    private final CustomerService customerService = new CustomerService(
            customerRepository, mock(SearchHistoryRepository.class), new ObjectMapper(),
            mock(DmsServiceClient.class), mock(RideServiceClient.class), mock(WalletServiceClient.class),
            mock(UamServiceClient.class), mock(TrustedContactAlertRepository.class),
            mock(DriverRatingFeedbackRepository.class), mock(SupportTicketRepository.class), new org.springframework.transaction.support.TransactionTemplate(org.mockito.Mockito.mock(org.springframework.transaction.PlatformTransactionManager.class)), org.mockito.Mockito.mock(com.rider.customerservice.client.FranchiseServiceClient.class));

    private void stored(EmergencyContactEmbeddable contact) {
        when(customerRepository.findById("c1"))
                .thenReturn(Optional.of(CustomerEntity.builder().id("c1").emergencyContact(contact).build()));
    }

    @Test
    void returnsNameAndPhoneWhenStored() {
        stored(EmergencyContactEmbeddable.builder().name("Meera").phone("+919800000001").build());

        EmergencyContactLookupResponse response = customerService.getEmergencyContact("c1");

        assertThat(response.name()).isEqualTo("Meera");
        assertThat(response.phone()).isEqualTo("+919800000001");
    }

    @Test
    void blankNameIsReturnedAsNull() {
        stored(EmergencyContactEmbeddable.builder().name("  ").phone("+919800000001").build());

        assertThat(customerService.getEmergencyContact("c1").name()).isNull();
    }

    @Test
    void noContactAtAllIsNotFound() {
        stored(null);

        assertThatThrownBy(() -> customerService.getEmergencyContact("c1")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void contactWithoutPhoneIsNotFound() {
        stored(EmergencyContactEmbeddable.builder().name("Meera").phone(" ").build());

        assertThatThrownBy(() -> customerService.getEmergencyContact("c1"))
                .isInstanceOf(NotFoundException.class)
                .hasMessageNotContaining("Meera");
    }

    @Test
    void unknownCustomerIsNotFound() {
        when(customerRepository.findById("nope")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> customerService.getEmergencyContact("nope")).isInstanceOf(NotFoundException.class);
    }
}
