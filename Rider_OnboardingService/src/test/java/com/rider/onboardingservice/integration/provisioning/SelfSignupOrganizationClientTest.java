package com.rider.onboardingservice.integration.provisioning;

import com.railcab.resilient.DownstreamUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SelfSignupOrganizationClientTest {

    private static WebClient respondingWith(HttpStatus status, String json, AtomicReference<ClientRequest> seen) {
        return WebClient.builder()
                .baseUrl("http://uam:9010/api/v1/uam")
                .exchangeFunction(request -> {
                    seen.set(request);
                    return Mono.just(ClientResponse.create(status)
                            .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                            .body(json)
                            .build());
                })
                .build();
    }

    @Test
    void resolveIsAGetWithTheServiceTokenAndReturnsTheId() {
        AtomicReference<ClientRequest> seen = new AtomicReference<>();
        var client = new SelfSignupOrganizationClient(respondingWith(HttpStatus.OK,
                "{\"success\":true,\"responseObject\":{\"organizationId\":\"t-1\",\"code\":\"ACME\",\"name\":\"Acme\"}}", seen), "tok");

        var org = client.resolve("APP_X", "ACME").orElseThrow();

        assertEquals("t-1", org.organizationId());
        assertEquals("GET", seen.get().method().name());
        assertEquals("http://uam:9010/api/v1/uam/internal/self-signup-organizations/resolve?applicationCode=APP_X&organizationCode=ACME",
                seen.get().url().toString());
        assertEquals("tok", seen.get().headers().getFirst(ApplicationProvisioningConstants.SERVICE_TOKEN_HEADER));
    }

    @Test
    void aNotFoundMeansNotEligibleNotAnOutage() {
        var client = new SelfSignupOrganizationClient(respondingWith(HttpStatus.NOT_FOUND,
                "{\"success\":false,\"message\":\"nope\"}", new AtomicReference<>()), "tok");

        assertTrue(client.resolve("APP_X", "NOPE").isEmpty());
    }

    @Test
    void aWrongServiceTokenIsAPlatformFaultNotAnApplicantMistake() {
        var client = new SelfSignupOrganizationClient(respondingWith(HttpStatus.UNAUTHORIZED, "{}", new AtomicReference<>()), "bad");

        assertThrows(DownstreamUnavailableException.class, () -> client.resolve("APP_X", "ACME"));
        assertThrows(DownstreamUnavailableException.class, () -> client.eligible("APP_X"));
    }

    @Test
    void aServerErrorIsAnOutage() {
        var client = new SelfSignupOrganizationClient(respondingWith(HttpStatus.INTERNAL_SERVER_ERROR, "{}", new AtomicReference<>()), "t");

        assertThrows(DownstreamUnavailableException.class, () -> client.eligible("APP_X"));
    }

    @Test
    void eligibleReadsTheListInOrder() {
        var client = new SelfSignupOrganizationClient(respondingWith(HttpStatus.OK,
                "{\"success\":true,\"responseObject\":[{\"organizationId\":\"a\",\"code\":\"A\",\"name\":\"Alpha\"},{\"organizationId\":\"b\",\"code\":\"B\",\"name\":\"Beta\"}]}",
                new AtomicReference<>()), "t");

        List<SelfSignupOrganizationClient.EligibleOrganization> list = client.eligible("APP_X");

        assertEquals(List.of("a", "b"), list.stream().map(SelfSignupOrganizationClient.EligibleOrganization::organizationId).toList());
    }

    @Test
    void anAnswerWithoutAnIdIsNotTrusted() {
        var client = new SelfSignupOrganizationClient(respondingWith(HttpStatus.OK,
                "{\"success\":true,\"responseObject\":{\"code\":\"A\"}}", new AtomicReference<>()), "t");

        assertThrows(DownstreamUnavailableException.class, () -> client.resolve("APP_X", "A"));
    }

    @Test
    void anUnsuccessfulEnvelopeIsAnOutage() {
        var client = new SelfSignupOrganizationClient(respondingWith(HttpStatus.OK,
                "{\"success\":false,\"message\":\"x\"}", new AtomicReference<>()), "t");

        assertThrows(DownstreamUnavailableException.class, () -> client.eligible("APP_X"));
    }
}
