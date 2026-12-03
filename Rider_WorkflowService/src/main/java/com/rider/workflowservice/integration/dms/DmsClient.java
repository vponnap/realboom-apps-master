package com.rider.workflowservice.integration.dms;

import com.rider.workflowservice.security.TenantAccessConstants;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import com.rider.workflowservice.exception.BadGatewayException;
import com.rider.workflowservice.exception.NotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;

/**
 * Client for Rider_DMS, the platform's document store: files attached to a workflow task are kept there, never in this
 * service's own database; the task only remembers the DMS document id. Same contract as Rider_OnboardingService's
 * client: multipart {@code POST /documents}, then server-to-server calls carry the shared {@code X-Gateway-Token}
 * (set on the WebClient) plus {@code X-User-Id} / {@code X-User-Role} so DMS's access check and audit see who acts.
 * Every failure surfaces as a {@link BadGatewayException}: an upload that silently failed must never look like it worked.
 *
 * <p>Every call runs through a {@link ResilientCaller} with an explicit timeout: uploads are UNSAFE (a timeout may
 * already have stored the file, so they are never repeated), reads are SAFE (retried on transient failures).
 */
@Component
@Slf4j
public class DmsClient {

    /** DMS's privileged role for service-to-service calls. */
    public static final String INTERNAL_ROLE = "INTERNAL_SERVICE";

    private final WebClient webClient;
    private final ResilientCaller uploads;
    private final ResilientCaller reads;

    public DmsClient(@Qualifier("dmsWebClient") WebClient webClient,
                     @Value("${workflow.http.dms-upload-timeout-ms:60000}") long uploadTimeoutMs,
                     @Value("${workflow.http.dms-read-timeout-ms:30000}") long readTimeoutMs) {
        this.webClient = webClient;
        // Separate breakers: a slow upload path must not stop reads, and an upload is never retried.
        this.uploads = new ResilientCaller("dms-upload",
                ResilienceProfile.defaults().withCallTimeout(Duration.ofMillis(uploadTimeoutMs)).withMaxAttempts(1));
        this.reads = new ResilientCaller("dms-read",
                ResilienceProfile.defaults().withCallTimeout(Duration.ofMillis(readTimeoutMs)).withMaxAttempts(2));
    }

    public DmsDocument upload(String category, String ownerId, byte[] bytes, String fileName, String callerId) {
        return upload(category, ownerId, bytes, fileName, callerId, null);
    }

    /**
     * Files a document for an organization: it is stored with that organization (X-Tenant-Id), so it is not left without an owner
     * that every organization's administrators could read.
     */
    public DmsDocument upload(String category, String ownerId, byte[] bytes, String fileName, String callerId, String tenantId) {        if (bytes == null || bytes.length == 0) {
            throw new BadGatewayException("No file was supplied for upload.");
        }
        MultipartBodyBuilder builder = new MultipartBodyBuilder();
        builder.part("category", category);
        builder.part("ownerId", ownerId);
        builder.part("file", new ByteArrayResource(bytes)).filename(StringUtils.hasText(fileName) ? fileName : "upload");
        try {
            DmsApiResponse<DmsDocument> response = uploads.callBlocking(() -> webClient.post()
                    .uri("/documents")
                    .headers(h -> {
                        identity(h, callerId);
                        if (StringUtils.hasText(tenantId)) {
                            h.set(TenantAccessConstants.TENANT_HEADER, tenantId.trim());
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
            log.error("DMS upload rejected (owner={}, category={}): {} {}", ownerId, category, e.getStatusCode(), e.getResponseBodyAsString());
            throw new BadGatewayException("Document upload was rejected: " + describe(e));
        } catch (Exception e) {
            log.error("DMS upload failed (owner={}, category={}): {}", ownerId, category, e.getMessage());
            throw new BadGatewayException("Unable to reach the document storage service to upload the document.");
        }
    }

    public DmsDocument metadata(String documentId, String callerId) {
        try {
            DmsApiResponse<DmsDocument> response = reads.callBlocking(() -> webClient.get()
                    .uri("/documents/metadata/{id}", documentId)
                    .headers(h -> identity(h, callerId))
                    .retrieve()
                    .bodyToMono(new ParameterizedTypeReference<DmsApiResponse<DmsDocument>>() {}), Idempotency.SAFE);
            if (response == null || response.responseObject() == null) {
                throw new BadGatewayException("Document storage returned no metadata for document " + documentId + ".");
            }
            return response.responseObject();
        } catch (BadGatewayException e) {
            throw e;
        } catch (WebClientResponseException e) {
            if (e.getStatusCode().value() == 404) {
                throw new NotFoundException("Document '" + documentId + "' does not exist in the document store.");
            }
            log.error("DMS metadata failed (id={}): {} {}", documentId, e.getStatusCode(), e.getResponseBodyAsString());
            throw new BadGatewayException("Document storage rejected the request: " + describe(e));
        } catch (Exception e) {
            log.error("DMS metadata call failed (id={}): {}", documentId, e.getMessage());
            throw new BadGatewayException("Unable to reach the document storage service.");
        }
    }

    /** The stored bytes, by DMS's authenticated download-by-object-key endpoint. */
    public byte[] download(DmsDocument document, String callerId) {
        if (document.category() == null || document.ownerId() == null || document.storedFileName() == null) {
            throw new BadGatewayException("Document storage did not describe where document " + document.id() + " is stored.");
        }
        try {
            byte[] bytes = reads.callBlocking(() -> webClient.get()
                    .uri(uri -> uri.pathSegment("documents", document.category(), document.ownerId(), document.storedFileName()).build())
                    .headers(h -> identity(h, callerId))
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

    private void identity(HttpHeaders headers, String callerId) {
        if (StringUtils.hasText(callerId)) {
            headers.set("X-User-Id", callerId);
        }
        headers.set("X-User-Role", INTERNAL_ROLE);
    }

    private String describe(WebClientResponseException e) {
        String body = e.getResponseBodyAsString();
        String detail = StringUtils.hasText(body) ? body : "HTTP " + e.getStatusCode().value() + " " + e.getStatusText();
        return e.getStatusCode().value() == 401
                ? detail + " -- Rider_DMS did not accept this service's X-Gateway-Token; set GATEWAY_FORWARD_KEY on the "
                + "workflow service to exactly the value configured on Rider_DMS."
                : detail;
    }
}
