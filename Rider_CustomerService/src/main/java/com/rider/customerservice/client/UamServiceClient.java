package com.rider.customerservice.client;

import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.Optional;

/**
 * Reads the caller's OWN account from Rider_UAM ({@code GET /users/me}) so a customer who has a
 * login but no profile row yet can have one built from it -- see
 * {@code CustomerService#getProfile}. The call carries the caller's own bearer token, exactly as
 * RideServiceClient does: UAM resolves the user from that token, so no service
 * identity or broader access is needed and nobody can read anyone else's account this way.
 *
 * Best-effort by design: any failure returns empty and the caller falls back to its normal
 * "customer not found" behaviour rather than turning a missing profile into a 5xx.
 */
@Component
@Slf4j
public class UamServiceClient {

    /** The identity details UAM holds that a customer profile row is built from. */
    public record UamAccount(String name, String email, String phoneNumber) {
    }

    private final WebClient webClient;

    private final ResilientCaller caller;

    public UamServiceClient(@Qualifier("uamWebClient") WebClient webClient,
                            @Qualifier("uamResilientCaller") ResilientCaller caller) {
        this.webClient = webClient;
        this.caller = caller;
    }

    public Optional<UamAccount> fetchMyAccount(String authorizationHeader) {
        if (!StringUtils.hasText(authorizationHeader)) {
            log.debug("No Authorization header on the request; skipping the Rider_UAM account lookup.");
            return Optional.empty();
        }
        try {
            JsonNode body = caller.callBlocking(() -> webClient.get()
                    .uri(ClientConstants.UAM_CURRENT_USER_PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorizationHeader)
                    .retrieve()
                    .bodyToMono(JsonNode.class), Idempotency.SAFE);
            JsonNode user = body != null ? body.path("responseObject") : null;
            if (user == null || user.isMissingNode() || user.isNull()) {
                log.warn("Rider_UAM /users/me returned no account details.");
                return Optional.empty();
            }
            String first = user.path("fullName").path("firstName").asText("");
            String last = user.path("fullName").path("lastName").asText("");
            String name = (first + " " + last).trim();
            if (name.isEmpty()) {
                name = user.path("userName").asText("");
            }
            JsonNode phone = user.path("phoneNumber");
            String number = phone.isObject() ? phone.path("number").asText("") : phone.asText("");
            return Optional.of(new UamAccount(
                    emptyToNull(name),
                    emptyToNull(user.path("email").asText("")),
                    emptyToNull(number)));
        } catch (DownstreamUnavailableException e) {
            log.warn("Rider_UAM unavailable ({}); continuing without the account lookup.", e.reason());
            return Optional.empty();
        } catch (WebClientResponseException e) {
            log.warn("Rider_UAM rejected the account lookup: {}", e.getStatusCode());
            return Optional.empty();
        }
    }

    private static String emptyToNull(String value) {
        return StringUtils.hasText(value) ? value : null;
    }
}
