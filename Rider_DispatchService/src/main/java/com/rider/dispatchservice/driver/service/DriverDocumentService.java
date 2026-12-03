package com.rider.dispatchservice.driver.service;

import com.rider.dispatchservice.client.DmsServiceClient;
import com.rider.dispatchservice.client.dto.DmsDocumentResponse;
import com.rider.dispatchservice.driver.DriverConstants;
import com.rider.dispatchservice.driver.dto.DriverDocumentResponse;
import com.rider.dispatchservice.driver.model.DriverDocumentType;
import com.rider.dispatchservice.security.SecurityConstants;
import com.rider.dispatchservice.shared.exception.BookingException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;

/**
 * Orchestrates driver KYC document upload/list against DMS (Rider_DMS, port 9104) via
 * {@link DmsServiceClient}. This service owns no document storage of its own — DMS is
 * the system of record; this layer only maps driver-facing document types onto DMS
 * categories and enforces caller-facing validation before spending a network round trip.
 */
@Service
@RequiredArgsConstructor
public class DriverDocumentService {

    private final DmsServiceClient dmsServiceClient;

    public DriverDocumentResponse upload(String driverId, DriverDocumentType documentType, MultipartFile file) {
        validate(file);
        DmsDocumentResponse stored = dmsServiceClient.upload(
                documentType.dmsCategory(), driverId, file, driverId, SecurityConstants.ROLE_DRIVER);
        return DriverDocumentResponse.from(documentType, stored);
    }

    public List<DriverDocumentResponse> list(String driverId) {
        List<DriverDocumentResponse> documents = new ArrayList<>();
        for (DriverDocumentType type : DriverDocumentType.values()) {
            List<DmsDocumentResponse> forType = dmsServiceClient.list(type.dmsCategory(), driverId, driverId, SecurityConstants.ROLE_DRIVER);
            for (DmsDocumentResponse doc : forType) {
                documents.add(DriverDocumentResponse.from(type, doc));
            }
        }
        return documents;
    }

    private void validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BookingException("No file was supplied for upload.");
        }
        if (file.getSize() > DriverConstants.MAX_DOCUMENT_SIZE_BYTES) {
            throw new BookingException("File exceeds the maximum allowed size of 10MB.");
        }
        String contentType = file.getContentType();
        if (!StringUtils.hasText(contentType) || !DriverConstants.ALLOWED_DOCUMENT_CONTENT_TYPES.contains(contentType)) {
            throw new BookingException(
                    "Unsupported file type" + (StringUtils.hasText(contentType) ? " '" + contentType + "'" : "")
                            + ". Allowed types: PDF, PNG, JPEG, WEBP.");
        }
    }
}
