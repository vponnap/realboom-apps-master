package com.rider.customerservice.client;

import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.customerservice.client.dto.DmsApiResponse;
import com.rider.customerservice.client.dto.DmsDocumentResponse;
import com.rider.customerservice.security.SecurityConstants;
import com.rider.customerservice.shared.constants.HttpHeaderConstants;
import com.rider.customerservice.shared.exception.DmsIntegrationException;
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

import java.util.List;

/**
 * HTTP client for Rider_DMS (the platform's general-purpose document management service,
 * port 9104) — used here to store/retrieve customer profile photos. This service does not
 * implement document storage itself; DMS is the system of record. Mirrors
 * Rider_DispatchService's DmsServiceClient (same DMS contract, same trust model).
 *
 * Contract (read from Rider_DMS's own source — see DocumentController/GatewayAuthFilter):
 *   POST {DMS_URL}/documents                       multipart: file, category, ownerId[, password, checksum]
 *                                                    -> 201 CommonResponseObject{responseObject: DocumentResponse}
 *   GET  {DMS_URL}/documents/metadata?category=&ownerId=
 *                                                    -> 200 CommonResponseObject{responseObject: List<DocumentResponse>}
 * DMS has no "customer profile photo" concept of its own — "category" is its general-purpose
 * scoping mechanism, so profile photos are stored under the fixed category
 * {@value #PROFILE_PHOTO_CATEGORY}, with ownerId = customerId.
 *
 * Auth: DMS's GatewayAuthFilter hard-rejects (401) any request missing a valid
 * X-Gateway-Token header (checked against its own "gateway-forward-key" property/
 * GATEWAY_FORWARD_KEY env var) before its own SecurityConfig is ever consulted — the same
 * shared-secret trust mechanism the real ApiGateway uses when forwarding end-user requests.
 * This is a direct server-to-server call bypassing the gateway, so it replicates that same
 * mechanism instead: it sends X-Gateway-Token (this service's own copy of the same shared
 * secret) plus X-User-Id/X-User-Role identifying the actual customer on whose behalf the
 * call is made, so DMS's owner-access check (caller id == ownerId) passes without relying
 * on the X-Gateway-Token-only "gateway"/INTERNAL_SERVICE fallback identity, and so DMS's
 * audit trail records the real customer rather than a generic service identity.
 *
 * Uses WebClient purely as an HTTP client, called synchronously via .block() — this
 * service's own controllers remain plain blocking @RestController endpoints.
 *
 * Unlike a best-effort enrichment read (e.g. Rider_DispatchService's LocationServiceClient,
 * which degrades to an empty result on failure), every failure here is surfaced to the
 * caller as a {@link DmsIntegrationException} — see that class's javadoc for why.
 */
@Component
@Slf4j
public class DmsServiceClient {

    public static final String PROFILE_PHOTO_CATEGORY = ClientConstants.DMS_PROFILE_PHOTO_CATEGORY;

    private final WebClient webClient;

    private final ResilientCaller caller;

    public DmsServiceClient(@Qualifier("dmsWebClient") WebClient webClient,
                            @Qualifier("dmsResilientCaller") ResilientCaller caller) {
        this.webClient = webClient;
        this.caller = caller;
    }

    public DmsDocumentResponse uploadProfilePhoto(String customerId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new DmsIntegrationException("No file was supplied for upload.");
        }
        MultipartBodyBuilder builder = new MultipartBodyBuilder();
        builder.part("category", PROFILE_PHOTO_CATEGORY);
        builder.part("ownerId", customerId);
        try {
            builder.part("file", file.getResource())
                    .filename(StringUtils.hasText(file.getOriginalFilename()) ? file.getOriginalFilename() : ClientConstants.DMS_DEFAULT_UPLOAD_FILENAME);
        } catch (Exception e) {
            throw new DmsIntegrationException("Unable to read the uploaded file: " + e.getMessage());
        }

        try {
            DmsApiResponse<DmsDocumentResponse> response = caller.callBlocking(() -> webClient.post()
                    .uri(ClientConstants.DMS_DOCUMENTS_PATH)
                    .headers(headers -> applyIdentityHeaders(headers, customerId))
                    .body(BodyInserters.fromMultipartData(builder.build()))
                    .retrieve()
                    .bodyToMono(new ParameterizedTypeReference<DmsApiResponse<DmsDocumentResponse>>() {}),
                    Idempotency.UNSAFE);
            if (response == null || response.responseObject() == null) {
                throw new DmsIntegrationException(
                        "Document storage service returned an empty response for customerId=" + customerId);
            }
            return response.responseObject();
        } catch (DmsIntegrationException | DownstreamUnavailableException e) {
            throw e;
        } catch (WebClientResponseException e) {
            log.error("DMS profile-photo upload rejected for customerId={}: {} {}",
                    customerId, e.getStatusCode(), e.getResponseBodyAsString());
            throw new DmsIntegrationException("Profile photo upload was rejected: " + summarize(e));
        } catch (Exception e) {
            log.error("DMS profile-photo upload call failed for customerId={}: {}", customerId, e.getMessage());
            throw new DmsIntegrationException("Unable to reach the document storage service to upload the profile photo.");
        }
    }

    public List<DmsDocumentResponse> listProfilePhotos(String customerId) {
        try {
            DmsApiResponse<List<DmsDocumentResponse>> response = caller.callBlocking(() -> webClient.get()
                    .uri(uriBuilder -> uriBuilder.path(ClientConstants.DMS_DOCUMENTS_METADATA_PATH)
                            .queryParam("category", PROFILE_PHOTO_CATEGORY)
                            .queryParam("ownerId", customerId)
                            .build())
                    .headers(headers -> applyIdentityHeaders(headers, customerId))
                    .retrieve()
                    .bodyToMono(new ParameterizedTypeReference<DmsApiResponse<List<DmsDocumentResponse>>>() {}),
                    Idempotency.SAFE);
            return response != null && response.responseObject() != null ? response.responseObject() : List.of();
        } catch (DownstreamUnavailableException e) {
            throw e;
        } catch (WebClientResponseException e) {
            log.error("DMS profile-photo lookup failed for customerId={}: {} {}",
                    customerId, e.getStatusCode(), e.getResponseBodyAsString());
            throw new DmsIntegrationException("Document storage service rejected the lookup: " + summarize(e));
        } catch (Exception e) {
            log.error("DMS profile-photo lookup call failed for customerId={}: {}", customerId, e.getMessage());
            throw new DmsIntegrationException("Unable to reach the document storage service to look up the profile photo.");
        }
    }

    private void applyIdentityHeaders(HttpHeaders headers, String customerId) {
        headers.set(HttpHeaderConstants.USER_ID_HEADER, customerId);
        headers.set(HttpHeaderConstants.USER_ROLE_HEADER, SecurityConstants.ROLE_CUSTOMER);
    }

    private String summarize(WebClientResponseException e) {
        String body = e.getResponseBodyAsString();
        return StringUtils.hasText(body) ? body : e.getStatusText();
    }
}
