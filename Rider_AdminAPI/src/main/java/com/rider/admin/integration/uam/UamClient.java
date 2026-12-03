package com.rider.admin.integration.uam;

import com.rider.admin.integration.IntegrationConstants;
import com.rider.admin.shared.security.SecurityConstants;
import org.springframework.http.HttpHeaders;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.railcab.resilient.ResilientCaller;
import com.rider.admin.integration.InternalApiErrors;
import com.rider.admin.integration.resilience.DownstreamDefaults;
import com.rider.admin.integration.resilience.ResilientCallers;
import com.rider.admin.shared.exception.riderException;

import lombok.extern.slf4j.Slf4j;

/**
 * Outbound client for Rider_UAM identity/permission lookups.
 *
 * CONTRACT (read directly from Rider_UAM's own source — see
 * {@code com.railcab.uam.users.UserController}):
 *   GET /users/by-phone/{phone}  -> 200 CommonResponseObject{success, responseObject: UamUserSummary|null}
 *   GET /users/{id}              -> 200 CommonResponseObject{success, responseObject: UamUserSummary}
 *   Auth: Authorization: Bearer <service JWT> (see {@link UamServiceTokenProvider}).
 *
 * {@code by-phone} returns success with a NULL {@code responseObject} when no account exists
 * for that phone -- this is a documented, expected outcome per UamUserController's own
 * javadoc ("no account yet" is valid, not an error) -- so that maps to {@link Optional#empty()},
 * not an exception. A 404 for {@code /users/{id}} is likewise "no such user".
 *
 * Both calls are GETs, so they run through the shared {@link ResilientCaller} (timeout, retry with
 * backoff, circuit breaker, bulkhead). An outage is NOT an empty result: it surfaces as a 503
 * {@link riderException} (see {@link InternalApiErrors}) so a caller can tell "no such user" from "UAM is
 * down". The one caller today, the driver-approval identity check, treats the lookup as a best-effort aid
 * and catches that itself.
 */
@Component
@Slf4j
public class UamClient {


    private final WebClient webClient;
    private final UamServiceTokenProvider tokenProvider;
    private final ResilientCaller caller;

    public UamClient(@Qualifier("uamWebClient") WebClient webClient, UamServiceTokenProvider tokenProvider,
                     ResilientCallers callers) {
        this.webClient = webClient;
        this.tokenProvider = tokenProvider;
        this.caller = callers.get(DownstreamDefaults.UAM);
    }

    public Optional<UamUserSummary> findByPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return Optional.empty();
        }
        return fetch(IntegrationConstants.UAM_USER_BY_PHONE_PATH, phone);
    }

    public Optional<UamUserSummary> findById(String userId) {
        if (userId == null || userId.isBlank()) {
            return Optional.empty();
        }
        return fetch(IntegrationConstants.UAM_USER_BY_KEY_PATH, userId);
    }

    private Optional<UamUserSummary> fetch(String uriTemplate, String key) {
        UamCommonResponse response;
        try {
            response = InternalApiErrors.get(IntegrationConstants.UAM_SERVICE, caller, () -> webClient.get()
                    .uri(uriTemplate, key)
                    .header(HttpHeaders.AUTHORIZATION, SecurityConstants.BEARER_PREFIX + tokenProvider.mintServiceToken())
                    .retrieve()
                    .bodyToMono(UamCommonResponse.class));
        } catch (riderException e) {
            if (e.getHttpStatus() == HttpStatus.NOT_FOUND) {
                return Optional.empty();
            }
            throw e;
        }
        if (response == null || !Boolean.TRUE.equals(response.success())) {
            log.warn("UamClient: UAM returned failure for {}", uriTemplate);
            return Optional.empty();
        }
        return Optional.ofNullable(response.responseObject());
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record UamCommonResponse(Boolean success, String message, UamUserSummary responseObject) {}
}
