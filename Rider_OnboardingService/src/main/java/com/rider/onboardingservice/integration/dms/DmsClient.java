package com.rider.onboardingservice.integration.dms;

import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.onboardingservice.exception.BadGatewayException;
import com.rider.onboardingservice.exception.NotFoundException;
import com.rider.onboardingservice.integration.OutboundCallProfiles;
import com.rider.onboardingservice.integration.dms.dto.DmsApiResponse;
import com.rider.onboardingservice.integration.dms.dto.DmsDocument;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * Client for Rider_DMS, the platform's document store -- onboarding documents (Aadhaar, licence,
 * RC, ...) are kept there, never in this service's own database; the submission's answer for a
 * DOCUMENT field is just the DMS document id. Same contract and trust mechanism as
 * Rider_DispatchService's DmsServiceClient (see its javadoc): multipart POST /documents, then
 * server-to-server calls carry the shared X-Gateway-Token (default header on the WebClient) plus
 * X-User-Id/X-User-Role so DMS's owner-access check and audit trail see who is acting.
 *
 * Applicants have no account yet, so uploads act as the submission itself (X-User-Id == the
 * submission id == the DMS ownerId, role APPLICANT); admin reads use the privileged
 * INTERNAL_SERVICE role. Every failure surfaces as a BadGatewayException (502) -- an upload that
 * silently failed must never look like it succeeded.
 */
@Component
@Slf4j
public class DmsClient {

    public static final String APPLICANT_ROLE = DmsConstants.APPLICANT_ROLE;
    public static final String INTERNAL_ROLE = DmsConstants.INTERNAL_ROLE;

    private final WebClient webClient;
    /** Uploads are UNSAFE (a timeout may already have stored the file) and never repeated; reads are retried. */
    private final ResilientCaller uploads = OutboundCallProfiles.dmsUploads();
    private final ResilientCaller reads = OutboundCallProfiles.dmsReads();

    public DmsClient(@Qualifier("dmsWebClient") WebClient webClient) {
        this.webClient = webClient;
    }

    public DmsDocument upload(String category, String ownerId, MultipartFile file, String callerId, String callerRole) {
        return upload(category, ownerId, file, callerId, callerRole, null);
    }

    /**
     * Uploads a file, acting as the given caller inside the given organization ({@code tenantId}, sent as
     * {@code X-Tenant-Id}; omitted when blank). Rider_DMS refuses a user upload that carries no organization.
     */
    public DmsDocument upload(String category, String ownerId, MultipartFile file, String callerId, String callerRole,
                              String tenantId) {
        return upload(category, ownerId, file, callerId, callerRole, tenantId, null);
    }

    /**
     * Uploads a file as {@link #upload(String, String, MultipartFile, String, String, String)} does, naming the DMS
     * document type whose rule (formats, size, retention) the file must satisfy. The type is sent as the
     * {@code documentType} part, trimmed; it is left out when blank, so DMS applies the category rule as before. DMS
     * refuses a named type whose category differs from {@code category}.
     */
    public DmsDocument upload(String category, String ownerId, MultipartFile file, String callerId, String callerRole,
                              String tenantId, String documentType) {
        if (file == null || file.isEmpty()) {
            throw new BadGatewayException("No file was supplied for upload.");
        }
        MultipartBodyBuilder builder = new MultipartBodyBuilder();
        builder.part(DmsConstants.CATEGORY_PART, category);
        builder.part(DmsConstants.OWNER_ID_PART, ownerId);
        if (StringUtils.hasText(documentType)) {
            builder.part(DmsConstants.DOCUMENT_TYPE_PART, documentType.trim());
        }
        try {
            builder.part(DmsConstants.FILE_PART, file.getResource())
                    .filename(StringUtils.hasText(file.getOriginalFilename()) ? file.getOriginalFilename() : "upload");
        } catch (Exception e) {
            throw new BadGatewayException("Unable to read the uploaded file: " + e.getMessage());
        }
        try {
            DmsApiResponse<DmsDocument> response = uploads.callBlocking(() -> webClient.post()
                    .uri("/documents")
                    .headers(h -> {
                        identity(h, callerId, callerRole);
                        if (StringUtils.hasText(tenantId)) {
                            h.set(DmsConstants.TENANT_ID_HEADER, tenantId.trim());
                        }
                    })
                    .body(BodyInserters.fromMultipartData(builder.build()))
                    .retrieve()
                    .bodyToMono(new ParameterizedTypeReference<DmsApiResponse<DmsDocument>>() {}), Idempotency.UNSAFE);
            if (response == null || response.responseObject() == null) {
                throw new BadGatewayException("Document storage returned an empty response.");
            }
            return response.responseObject();
        } catch (BadGatewayException e) {
            throw e;
        } catch (WebClientResponseException e) {
            log.error("DMS upload rejected (owner={}, category={}, documentType={}): {} {}", ownerId, category, documentType,
                    e.getStatusCode(), e.getResponseBodyAsString());
            throw new BadGatewayException("Document upload was rejected: " + describe(e));
        } catch (Exception e) {
            log.error("DMS upload failed (owner={}, category={}): {}", ownerId, category, e.getMessage());
            throw new BadGatewayException("Unable to reach the document storage service to upload the document.");
        }
    }

    public DmsDocument metadata(String documentId, String callerId, String callerRole) {
        try {
            DmsApiResponse<DmsDocument> response = reads.callBlocking(() -> webClient.get()
                    .uri("/documents/metadata/{id}", documentId)
                    .headers(h -> identity(h, callerId, callerRole))
                    .retrieve()
                    .bodyToMono(new ParameterizedTypeReference<DmsApiResponse<DmsDocument>>() {}), Idempotency.SAFE);
            if (response == null || response.responseObject() == null) {
                throw new BadGatewayException("Document storage returned no metadata for document " + documentId + ".");
            }
            return response.responseObject();
        } catch (BadGatewayException e) {
            throw e;
        } catch (WebClientResponseException e) {
            log.error("DMS metadata failed (id={}): {} {}", documentId, e.getStatusCode(), e.getResponseBodyAsString());
            if (e.getStatusCode().value() == 404) {
                // Not a DMS document id at all -- e.g. a file NAME saved by an older app build
                // that never uploaded the file. Callers treat this as "no stored file".
                throw new NotFoundException("Document '" + documentId + "' does not exist in the document store.");
            }
            throw new BadGatewayException("Document storage rejected the request: " + describe(e));
        } catch (Exception e) {
            log.error("DMS metadata call failed (id={}): {}", documentId, e.getMessage());
            throw new BadGatewayException("Unable to reach the document storage service.");
        }
    }

    /**
     * Fetches the stored bytes with DMS's authenticated download-by-object-key endpoint
     * ({@code GET /documents/{category}/{ownerId}/{storedFileName}}), acting as the privileged
     * service identity. One call, one credential -- deliberately not the token-URL flow (ask for a
     * short-lived URL, then redeem it), which is meant for handing a link to a browser and adds a
     * second hop that doesn't pass through the same identity check.
     */
    public byte[] download(DmsDocument document, String callerId, String callerRole) {
        if (document.category() == null || document.ownerId() == null || document.storedFileName() == null) {
            throw new BadGatewayException("Document storage did not describe where document " + document.id() + " is stored.");
        }
        try {
            byte[] bytes = reads.callBlocking(() -> webClient.get()
                    .uri(uri -> uri.pathSegment("documents", document.category(), document.ownerId(), document.storedFileName()).build())
                    .headers(h -> identity(h, callerId, callerRole))
                    .retrieve()
                    .bodyToMono(byte[].class), Idempotency.SAFE);
            if (bytes == null) {
                throw new BadGatewayException("Document storage returned an empty file.");
            }
            return bytes;
        } catch (BadGatewayException e) {
            throw e;
        } catch (WebClientResponseException e) {
            log.error("DMS download failed (id={}): {} {}", document.id(), e.getStatusCode(), e.getResponseBodyAsString());
            throw new BadGatewayException("Document download was rejected: " + describe(e));
        } catch (Exception e) {
            log.error("DMS download call failed (id={}): {}", document.id(), e.getMessage());
            throw new BadGatewayException("Unable to reach the document storage service to download the document.");
        }
    }

    private void identity(HttpHeaders headers, String callerId, String callerRole) {
        if (StringUtils.hasText(callerId)) {
            headers.set(DmsConstants.USER_ID_HEADER, callerId);
        }
        if (StringUtils.hasText(callerRole)) {
            headers.set(DmsConstants.USER_ROLE_HEADER, callerRole);
        }
    }

    /** Adds the likely fix when DMS refuses the service's own credentials (401), the usual first-deploy gap. */
    private String describe(WebClientResponseException e) {
        if (e.getStatusCode().value() == 401) {
            return summarize(e) + " -- Rider_DMS did not accept this service's X-Gateway-Token; set GATEWAY_FORWARD_KEY on "
                    + "the onboarding service to exactly the value configured on Rider_DMS.";
        }
        return summarize(e);
    }

    private String summarize(WebClientResponseException e) {
        String body = e.getResponseBodyAsString();
        return StringUtils.hasText(body) ? body : "HTTP " + e.getStatusCode().value() + " " + e.getStatusText();
    }
}
