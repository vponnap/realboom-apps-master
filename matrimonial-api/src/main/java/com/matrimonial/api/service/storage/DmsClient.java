package com.matrimonial.api.service.storage;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.matrimonial.api.config.DmsProperties;
import com.matrimonial.api.exception.DocumentRejectedException;
import com.matrimonial.api.util.ServiceCallConstants;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;
import java.util.Optional;

/**
 * Talks to Rider_DMS: uploads a file (which DMS validates, scans for malware, versions and records), reads it back and
 * deletes it. Calls carry the gateway token and act as the internal service, filing each file under its owner. An upload
 * is not repeated (it is not idempotent); reads are retried safely. An outage surfaces as
 * {@code DownstreamUnavailableException}.
 */
@Component
public class DmsClient {

    /** Kept for callers and tests that read it here; the value lives in {@link StorageConstants}. */
    static final String DEFAULT_REJECTION_MESSAGE = StorageConstants.DEFAULT_REJECTION_MESSAGE;

    /** Where DMS keeps an uploaded file. */
    public record Uploaded(String documentId, String objectKey, String scanStatus) {
    }

    /** An existing DMS document, described. */
    public record Described(String documentId, String objectKey, String contentType, long sizeBytes, String scanStatus) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Document(String id, String category, String ownerId, String storedFileName, String scanStatus, String contentType,
                    long sizeBytes, String objectKey) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Envelope(Document responseObject) {
    }

    /** DMS's error envelope; only its message is used. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record ErrorBody(String message) {
    }

    private final WebClient webClient;
    private final ResilientCaller caller;
    private final ResilientCaller uploadCaller;
    private final String category;
    private final String gatewayToken;
    private final DmsProperties properties;

    public DmsClient(DmsProperties properties) {
        Duration timeout = Duration.ofMillis(Math.max(properties.getTimeoutMs(), ServiceCallConstants.MIN_CALL_TIMEOUT_MS));
        this.webClient = WebClient.builder().baseUrl(properties.getBaseUrl())
                .clientConnector(new ReactorClientHttpConnector(HttpClient.create().responseTimeout(timeout)))
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(properties.getMaxFileBytes()))
                .filter(CorrelationIdPropagation.filter())
                .build();
        this.caller = new ResilientCaller(StorageConstants.DMS_CALLER, ResilienceProfile.defaults().withCallTimeout(timeout));
        this.uploadCaller = new ResilientCaller(StorageConstants.DMS_UPLOAD_CALLER,
                ResilienceProfile.defaults().withCallTimeout(timeout).withMaxAttempts(StorageConstants.UPLOAD_MAX_ATTEMPTS));
        this.category = properties.getCategory();
        this.gatewayToken = properties.getGatewayToken();
        this.properties = properties;
    }

    /** Uploads with no upload purpose, so no {@code documentType} is sent (DMS applies the category rule only). */
    public Uploaded upload(String ownerId, String fileName, String contentType, byte[] content) {
        return upload(ownerId, fileName, contentType, content, null);
    }

    /**
     * Uploads a file for {@code purpose}. When the purpose is mapped to a document type in {@code app.dms.document-types},
     * the {@code documentType} part is sent and DMS validates the file against that type; otherwise nothing extra is sent.
     *
     * @throws DocumentRejectedException (400) when DMS refuses the file or the named type
     * @throws com.railcab.resilient.DownstreamUnavailableException (503) when DMS is down or cannot scan the file
     */
    public Uploaded upload(String ownerId, String fileName, String contentType, byte[] content, DmsUploadPurpose purpose) {
        MultipartBodyBuilder body = new MultipartBodyBuilder();
        body.part(StorageConstants.FILE_PART, new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return fileName;
            }
        }).contentType(MediaType.parseMediaType(contentType));
        body.part(StorageConstants.CATEGORY_PART, category);
        body.part(StorageConstants.OWNER_ID_PART, ownerId);
        Optional<String> documentType = properties.documentTypeFor(purpose);
        documentType.ifPresent(code -> body.part(StorageConstants.DOCUMENT_TYPE_PART, code));
        Envelope envelope;
        try {
            envelope = uploadCaller.callBlocking(() -> webClient.post().uri(StorageConstants.DOCUMENTS_PATH)
                    .headers(h -> identity(h, ownerId))
                    .body(BodyInserters.fromMultipartData(body.build()))
                    .retrieve().bodyToMono(Envelope.class), Idempotency.UNSAFE);
        } catch (WebClientResponseException e) {
            if (e.getStatusCode().value() == HttpStatus.BAD_REQUEST.value()) {
                throw new DocumentRejectedException(rejectionMessage(e));
            }
            throw e;
        }
        if (envelope == null || envelope.responseObject() == null || envelope.responseObject().id() == null) {
            throw new IllegalStateException("The document store did not return a document id");
        }
        Document document = envelope.responseObject();
        return new Uploaded(document.id(), objectKey(document), document.scanStatus());
    }

    /** What DMS holds about a document another service already uploaded (for example the onboarding selfie). */
    public Described describe(String documentId) {
        Envelope envelope = caller.callBlocking(() -> webClient.get().uri(StorageConstants.DOCUMENTS_PATH + StorageConstants.METADATA_PATH_SUFFIX, documentId)
                .headers(h -> identity(h, ServiceCallConstants.SERVICE_NAME))
                .retrieve().bodyToMono(Envelope.class), Idempotency.SAFE);
        if (envelope == null || envelope.responseObject() == null) {
            throw new IllegalStateException("The document store has no document " + documentId);
        }
        Document document = envelope.responseObject();
        return new Described(document.id(), objectKey(document), document.contentType(), document.sizeBytes(), document.scanStatus());
    }

    public byte[] download(String objectKey, String ownerId) {
        byte[] bytes = caller.callBlocking(() -> webClient.get()
                .uri(uri -> uri.path(StorageConstants.DOCUMENTS_PATH + "/").path(objectKey).build())
                .headers(h -> identity(h, ownerId))
                .retrieve().bodyToMono(byte[].class), Idempotency.SAFE);
        return bytes == null ? new byte[0] : bytes;
    }

    public void delete(String documentId, String ownerId) {
        caller.callBlocking(() -> webClient.delete().uri(StorageConstants.DOCUMENTS_PATH + StorageConstants.METADATA_PATH_SUFFIX, documentId)
                .headers(h -> identity(h, ownerId))
                .retrieve().toBodilessEntity(), Idempotency.SAFE);
    }

    /** DMS's own message for a 400, trimmed; a generic one when DMS sent none. Never the raw body or a stack trace. */
    static String rejectionMessage(WebClientResponseException e) {
        try {
            ErrorBody error = new com.fasterxml.jackson.databind.ObjectMapper()
                    .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
                    .readValue(e.getResponseBodyAsByteArray(), ErrorBody.class);
            if (error != null && error.message() != null && !error.message().isBlank()) {
                String message = error.message().strip();
                return message.length() > StorageConstants.MAX_DMS_MESSAGE_LENGTH ? message.substring(0, StorageConstants.MAX_DMS_MESSAGE_LENGTH) : message;
            }
        } catch (java.io.IOException | RuntimeException ignored) {
            // an unreadable body falls back to the generic message
        }
        return StorageConstants.DEFAULT_REJECTION_MESSAGE;
    }

    /**
     * The object key DMS serves a file at. DMS reports it ({@code <organization>/<category>/<type>/<ownerId>/<file>} for new uploads),
     * and that is what is used; the older {@code category/ownerId/storedFileName} shape is only rebuilt for a DMS that does not say.
     */
    static String objectKey(Document document) {
        if (document.objectKey() != null && !document.objectKey().isBlank()) {
            return document.objectKey();
        }
        return document.category() + "/" + document.ownerId() + "/" + document.storedFileName();
    }

    private void identity(HttpHeaders headers, String ownerId) {
        if (gatewayToken != null && !gatewayToken.isBlank()) {
            headers.set(ServiceCallConstants.GATEWAY_TOKEN_HEADER, gatewayToken);
        }
        headers.set(StorageConstants.USER_HEADER, ownerId);
        headers.set(StorageConstants.ROLE_HEADER, StorageConstants.INTERNAL_ROLE);
        String tenantId = properties.getTenantId();
        if (tenantId != null && !tenantId.isBlank()) {
            headers.set(ServiceCallConstants.TENANT_HEADER, tenantId.trim());
        }
    }
}
