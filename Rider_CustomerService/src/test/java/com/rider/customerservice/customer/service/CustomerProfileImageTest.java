package com.rider.customerservice.customer.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.customerservice.client.DmsServiceClient;
import com.rider.customerservice.client.WalletServiceClient;
import com.rider.customerservice.client.RideServiceClient;
import com.rider.customerservice.client.UamServiceClient;
import com.rider.customerservice.client.dto.DmsDocumentResponse;
import com.rider.customerservice.customer.dto.ProfileImageResponse;
import com.rider.customerservice.customer.entity.CustomerEntity;
import com.rider.customerservice.customer.repository.CustomerRepository;
import com.rider.customerservice.customer.repository.SearchHistoryRepository;
import com.rider.customerservice.customer.repository.TrustedContactAlertRepository;
import com.rider.customerservice.rating.repository.DriverRatingFeedbackRepository;
import com.rider.customerservice.shared.exception.CustomerServiceException;
import com.rider.customerservice.shared.exception.DmsIntegrationException;
import com.rider.customerservice.shared.exception.NotFoundException;
import com.rider.customerservice.support.repository.SupportTicketRepository;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies CustomerService's profile-image contract with DmsServiceClient: (a) a
 * successful upload reaches the client and returns the expected reference (and caches it
 * onto CustomerEntity), and (b) a DMS failure is surfaced to the caller as a
 * DmsIntegrationException rather than being swallowed (unlike a best-effort enrichment
 * read elsewhere in this platform).
 */
class CustomerProfileImageTest {

    private final CustomerRepository customerRepository = mock(CustomerRepository.class);
    private final SearchHistoryRepository searchHistoryRepository = mock(SearchHistoryRepository.class);
    private final DmsServiceClient dmsServiceClient = mock(DmsServiceClient.class);
    private final RideServiceClient rideServiceClient = mock(RideServiceClient.class);
    private final WalletServiceClient walletServiceClient = mock(WalletServiceClient.class);
    private final TrustedContactAlertRepository trustedContactAlertRepository = mock(TrustedContactAlertRepository.class);
    private final DriverRatingFeedbackRepository driverRatingFeedbackRepository = mock(DriverRatingFeedbackRepository.class);
    private final SupportTicketRepository supportTicketRepository = mock(SupportTicketRepository.class);
    private final org.springframework.transaction.PlatformTransactionManager transactionManager =
            mock(org.springframework.transaction.PlatformTransactionManager.class);
    private final CustomerService customerService = new CustomerService(
            customerRepository, searchHistoryRepository, new ObjectMapper(), dmsServiceClient,
            rideServiceClient, walletServiceClient, mock(UamServiceClient.class),
            trustedContactAlertRepository, driverRatingFeedbackRepository, supportTicketRepository,
            new org.springframework.transaction.support.TransactionTemplate(transactionManager), org.mockito.Mockito.mock(com.rider.customerservice.client.FranchiseServiceClient.class));

    @Test
    void uploadReachesDmsClientAndCachesReferenceOnCustomer() {
        CustomerEntity customer = CustomerEntity.builder().id("cust-1").build();
        when(customerRepository.findById("cust-1")).thenReturn(Optional.of(customer));

        MockMultipartFile file = new MockMultipartFile(
                "file", "selfie.png", "image/png", "png-bytes".getBytes());
        DmsDocumentResponse stored = new DmsDocumentResponse(
                "doc-999", "customer-profile-photo", "cust-1", "selfie.png", "a1b2_selfie.png",
                "/api/v1/documents/customer-profile-photo/cust-1/a1b2_selfie.png", "local", null,
                "checksum", "image/png", file.getSize(), "UPLOADED", "CLEAN", null,
                null, false, Instant.now());
        when(dmsServiceClient.uploadProfilePhoto(eq("cust-1"), any())).thenReturn(stored);

        ProfileImageResponse response = customerService.uploadProfileImage("cust-1", file);

        assertThat(response.documentId()).isEqualTo("doc-999");
        assertThat(response.fileName()).isEqualTo("selfie.png");
        assertThat(customer.getProfileImageMetadataId()).isEqualTo("doc-999");
        assertThat(customer.getProfileImageFileName()).isEqualTo("selfie.png");
        assertThat(customer.getProfileImageStatus()).isEqualTo("UPLOADED");
        verify(customerRepository).save(customer);
        verify(dmsServiceClient).uploadProfilePhoto("cust-1", file);
        org.mockito.InOrder order = org.mockito.Mockito.inOrder(dmsServiceClient, transactionManager, customerRepository);
        order.verify(dmsServiceClient).uploadProfilePhoto("cust-1", file);
        order.verify(transactionManager).getTransaction(any());
        order.verify(customerRepository).save(customer);
        order.verify(transactionManager).commit(any());
    }

    @Test
    void dmsFailureSurfacesAsIntegrationExceptionInsteadOfBeingSwallowed() {
        CustomerEntity customer = CustomerEntity.builder().id("cust-1").build();
        when(customerRepository.findById("cust-1")).thenReturn(Optional.of(customer));

        MockMultipartFile file = new MockMultipartFile(
                "file", "selfie.png", "image/png", "png-bytes".getBytes());
        when(dmsServiceClient.uploadProfilePhoto(eq("cust-1"), any()))
                .thenThrow(new DmsIntegrationException("Unable to reach the document storage service to upload the profile photo."));

        assertThatThrownBy(() -> customerService.uploadProfileImage("cust-1", file))
                .isInstanceOf(DmsIntegrationException.class)
                .hasMessageContaining("document storage service");
        // the upload runs before any transaction, so a DMS failure never opened (or rolled back) one
        verify(transactionManager, org.mockito.Mockito.never()).getTransaction(any());
        verify(customerRepository, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void oversizedFileIsRejectedBeforeCallingDms() {
        CustomerEntity customer = CustomerEntity.builder().id("cust-1").build();
        when(customerRepository.findById("cust-1")).thenReturn(Optional.of(customer));

        byte[] tooLarge = new byte[11 * 1024 * 1024];
        MockMultipartFile file = new MockMultipartFile("file", "big.png", "image/png", tooLarge);

        assertThatThrownBy(() -> customerService.uploadProfileImage("cust-1", file))
                .isInstanceOf(CustomerServiceException.class)
                .hasMessageContaining("maximum allowed size");
    }

    @Test
    void getProfileImageReturnsNewestDocumentFromDms() {
        when(customerRepository.findById("cust-1")).thenReturn(Optional.of(CustomerEntity.builder().id("cust-1").build()));
        DmsDocumentResponse older = new DmsDocumentResponse(
                "doc-1", "customer-profile-photo", "cust-1", "old.png", "old.png", null, "local",
                null, null, "image/png", 10, "UPLOADED", "CLEAN", null, null, false, Instant.now().minusSeconds(60));
        DmsDocumentResponse newer = new DmsDocumentResponse(
                "doc-2", "customer-profile-photo", "cust-1", "new.png", "new.png", null, "local",
                null, null, "image/png", 20, "UPLOADED", "CLEAN", null, null, false, Instant.now());
        when(dmsServiceClient.listProfilePhotos("cust-1")).thenReturn(List.of(older, newer));

        ProfileImageResponse response = customerService.getProfileImage("cust-1");

        assertThat(response.documentId()).isEqualTo("doc-2");
    }

    @Test
    void getProfileImageThrowsNotFoundWhenNoneOnFile() {
        when(customerRepository.findById("cust-1")).thenReturn(Optional.of(CustomerEntity.builder().id("cust-1").build()));
        when(dmsServiceClient.listProfilePhotos("cust-1")).thenReturn(List.of());

        assertThatThrownBy(() -> customerService.getProfileImage("cust-1"))
                .isInstanceOf(NotFoundException.class);
    }
}
