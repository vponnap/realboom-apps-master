package com.rider.admin.integration.dms;

import com.rider.admin.integration.IntegrationConstants;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;

import com.railcab.resilient.ResilientCaller;
import com.rider.admin.integration.InternalApiErrors;
import com.rider.admin.integration.resilience.DownstreamDefaults;
import com.rider.admin.integration.resilience.ResilientCallers;
import com.rider.admin.shared.exception.riderException;

import lombok.extern.slf4j.Slf4j;

/**
 * Outbound client for Rider_DMS driver KYC document listing (read-only — AdminAPI does not
 * upload documents, so only the {@code list}-style call is implemented here).
 *
 * CONTRACT (read directly from Rider_DMS's own source, mirrored from
 * Rider_DispatchService's {@code com.rider.dispatchservice.client.DmsServiceClient}):
 *   GET {DMS_URL}/documents/metadata?category=&ownerId=
 *       -> 200 CommonResponseObject{responseObject: List<DocumentResponse>}
 *
 * Auth: DMS's GatewayAuthFilter hard-rejects (401) any request missing a valid
 * X-Gateway-Token header (a default header already set on the {@code dmsWebClient} bean)
 * before its own SecurityConfig is ever consulted. X-User-Id/X-User-Role are also sent so
 * DMS's owner-access check and audit trail record the real caller (the admin operator)
 * rather than a generic service identity.
 *
 * Every call is a GET and runs through the shared {@link ResilientCaller} (timeout, retry with
 * backoff, circuit breaker, bulkhead). A category DMS answers "not found" for counts as having no
 * documents; an outage is NOT an empty list: it surfaces as a 503 {@link riderException} so a driver is never
 * shown as having no KYC documents just because DMS is down. The caller decides whether to degrade.
 */
@Component
@Slf4j
public class DmsClient {


    private final WebClient webClient;
    private final ResilientCaller caller;

    public DmsClient(@Qualifier("dmsWebClient") WebClient webClient, ResilientCallers callers) {
        this.webClient = webClient;
        this.caller = callers.get(DownstreamDefaults.DMS);
    }

    public List<DmsDocumentResponse> listForDriver(String driverId, String callerAdminUserId) {
        List<DmsDocumentResponse> results = new ArrayList<>();
        for (DriverDocumentType type : DriverDocumentType.values()) {
            results.addAll(listByCategory(type.dmsCategory(), driverId, callerAdminUserId));
        }
        return results;
    }

    private List<DmsDocumentResponse> listByCategory(String category, String ownerId, String callerAdminUserId) {
        try {
            DmsApiResponse<List<DmsDocumentResponse>> response = InternalApiErrors.get(IntegrationConstants.DMS_SERVICE, caller,
                    () -> webClient.get()
                            .uri(uriBuilder -> uriBuilder.path(IntegrationConstants.DMS_DOCUMENT_METADATA_PATH)
                                    .queryParam("category", category)
                                    .queryParam("ownerId", ownerId)
                                    .build())
                            .headers(headers -> applyIdentityHeaders(headers, callerAdminUserId))
                            .retrieve()
                            .bodyToMono(new ParameterizedTypeReference<DmsApiResponse<List<DmsDocumentResponse>>>() {}));
            return response != null && response.responseObject() != null ? response.responseObject() : List.of();
        } catch (riderException e) {
            if (e.getHttpStatus() == HttpStatus.NOT_FOUND) {
                log.warn("DmsClient: no documents for ownerId={} category={}: {}", ownerId, category, e.getMessage());
                return List.of();
            }
            throw e;
        }
    }

    private void applyIdentityHeaders(HttpHeaders headers, String callerAdminUserId) {
        if (StringUtils.hasText(callerAdminUserId)) {
            headers.set(IntegrationConstants.USER_ID_HEADER, callerAdminUserId);
        }
        headers.set(IntegrationConstants.USER_ROLE_HEADER, IntegrationConstants.DMS_CALLER_ROLE);
    }
}
