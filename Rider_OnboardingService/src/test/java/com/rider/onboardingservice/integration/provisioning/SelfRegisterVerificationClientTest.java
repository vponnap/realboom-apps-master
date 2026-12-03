package com.rider.onboardingservice.integration.provisioning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClient;

import reactor.core.publisher.Mono;

/** The token check against a stubbed UAM: the call carries the service identity and a refusal never counts as verified. */
class SelfRegisterVerificationClientTest {

    private final List<ClientRequest> requests = new ArrayList<>();

    private SelfRegisterVerificationClient client(HttpStatus status, String body) {
        ExchangeFunction exchange = request -> {
            requests.add(request);
            return Mono.just(ClientResponse.create(status).header("Content-Type", MediaType.APPLICATION_JSON_VALUE).body(body).build());
        };
        return new SelfRegisterVerificationClient(WebClient.builder().baseUrl("http://uam.test/api/v1/uam").exchangeFunction(exchange).build(), "secret-token");
    }

    @Test
    void aVerifiedAnswerIsTrueAndTheCallIsMadeAsTheServiceNotTheApplicant() {
        boolean verified = client(HttpStatus.OK, "{\"success\":true,\"responseObject\":{\"verified\":true}}")
                .spend("jane@example.com", "tok", "APP_X");

        assertTrue(verified);
        assertEquals(1, requests.size());
        assertEquals("/api/v1/uam/internal/self-register/verify-token", requests.get(0).url().getPath());
        assertEquals("secret-token", requests.get(0).headers().getFirst(ApplicationProvisioningConstants.SERVICE_TOKEN_HEADER));
    }

    @Test
    void theSetPasswordCodeIsRequestedAsTheServiceAndAFailureNeverReachesTheCaller() {
        client(HttpStatus.OK, "{\"success\":true}").sendSetPasswordCode("jane@example.com");

        assertEquals(1, requests.size());
        assertEquals("/api/v1/uam/internal/self-register/send-password-code", requests.get(0).url().getPath());
        assertEquals("secret-token", requests.get(0).headers().getFirst(ApplicationProvisioningConstants.SERVICE_TOKEN_HEADER));

        client(HttpStatus.SERVICE_UNAVAILABLE, "{}").sendSetPasswordCode("jane@example.com");
    }

    @Test
    void anUnverifiedAnswerAnErrorAndAnEmptyBodyAreAllNotVerified() {
        assertFalse(client(HttpStatus.OK, "{\"success\":true,\"responseObject\":{\"verified\":false}}").spend("a@x.com", "t", "APP_X"));
        assertFalse(client(HttpStatus.OK, "{\"success\":false}").spend("a@x.com", "t", "APP_X"));
        assertFalse(client(HttpStatus.UNAUTHORIZED, "{}").spend("a@x.com", "t", "APP_X"));
        assertFalse(client(HttpStatus.BAD_REQUEST, "{}").spend("a@x.com", "t", "APP_X"));
    }
}
