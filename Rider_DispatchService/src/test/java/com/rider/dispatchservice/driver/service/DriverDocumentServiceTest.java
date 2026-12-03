package com.rider.dispatchservice.driver.service;

import com.rider.dispatchservice.client.DmsServiceClient;
import com.rider.dispatchservice.client.dto.DmsDocumentResponse;
import com.rider.dispatchservice.driver.dto.DriverDocumentResponse;
import com.rider.dispatchservice.driver.model.DriverDocumentType;
import com.rider.dispatchservice.shared.exception.BookingException;
import com.rider.dispatchservice.shared.exception.DmsIntegrationException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies DriverDocumentService's contract with DmsServiceClient: (a) a successful upload
 * reaches the client with the right category/ownerId/identity headers and returns the
 * mapped reference, and (b) a DMS failure is surfaced to the caller as a
 * DmsIntegrationException rather than being swallowed (unlike LocationServiceClient/
 * RideServiceClient's best-effort reads elsewhere in this service).
 */
class DriverDocumentServiceTest {

    private final DmsServiceClient dmsServiceClient = mock(DmsServiceClient.class);
    private final DriverDocumentService driverDocumentService = new DriverDocumentService(dmsServiceClient);

    @Test
    void uploadReachesDmsClientAndReturnsMappedReference() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "license.pdf", "application/pdf", "pdf-bytes".getBytes());

        DmsDocumentResponse stored = new DmsDocumentResponse(
                "doc-123", "driver-license", "driver-1", "license.pdf", "a1b2_license.pdf",
                "/api/v1/documents/driver-license/driver-1/a1b2_license.pdf", "local", null,
                "checksum", "application/pdf", file.getSize(), "UPLOADED", "CLEAN", null,
                null, false, Instant.now());
        when(dmsServiceClient.upload(eq("driver-license"), eq("driver-1"), any(), eq("driver-1"), eq("DRIVER")))
                .thenReturn(stored);

        DriverDocumentResponse response = driverDocumentService.upload("driver-1", DriverDocumentType.LICENSE, file);

        assertThat(response.getDocumentId()).isEqualTo("doc-123");
        assertThat(response.getDocumentType()).isEqualTo(DriverDocumentType.LICENSE);
        assertThat(response.getOriginalFileName()).isEqualTo("license.pdf");
        assertThat(response.getStatus()).isEqualTo("UPLOADED");
        verify(dmsServiceClient).upload("driver-license", "driver-1", file, "driver-1", "DRIVER");
    }

    @Test
    void dmsFailureSurfacesAsIntegrationExceptionInsteadOfBeingSwallowed() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "license.pdf", "application/pdf", "pdf-bytes".getBytes());
        when(dmsServiceClient.upload(anyString(), anyString(), any(), anyString(), anyString()))
                .thenThrow(new DmsIntegrationException("Unable to reach the document storage service to upload the document."));

        assertThatThrownBy(() -> driverDocumentService.upload("driver-1", DriverDocumentType.LICENSE, file))
                .isInstanceOf(DmsIntegrationException.class)
                .hasMessageContaining("document storage service");
    }

    @Test
    void oversizedFileIsRejectedBeforeCallingDms() {
        byte[] tooLarge = new byte[11 * 1024 * 1024];
        MockMultipartFile file = new MockMultipartFile("file", "big.pdf", "application/pdf", tooLarge);

        assertThatThrownBy(() -> driverDocumentService.upload("driver-1", DriverDocumentType.LICENSE, file))
                .isInstanceOf(BookingException.class)
                .hasMessageContaining("maximum allowed size");
    }
}
