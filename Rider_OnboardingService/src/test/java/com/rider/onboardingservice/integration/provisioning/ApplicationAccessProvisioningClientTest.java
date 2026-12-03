package com.rider.onboardingservice.integration.provisioning;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.codec.HttpMessageWriter;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.mock.http.client.reactive.MockClientHttpRequest;
import org.springframework.web.reactive.function.BodyInserter;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApplicationAccessProvisioningClientTest {

    private static final String APP = ApplicationProvisioningConstants.MATRIMONY_APPLICATION_CODE;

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
    void callsTheInternalEndpointWithTheServiceTokenAndReadsTheResult() {
        AtomicReference<ClientRequest> seen = new AtomicReference<>();
        var client = new ApplicationAccessProvisioningClient(respondingWith(HttpStatus.OK,
                "{\"success\":true,\"responseObject\":{\"userId\":\"u-1\",\"created\":false,\"applicationCodes\":[\"RIDER\",\"PASUPU_KUMKUMA_MATRIMONY_APP\"]}}",
                seen), "s3cret");

        var result = client.provisionUser("Asha", "9876543210", "asha@example.com", "CUSTOMER", APP);

        assertEquals("u-1", result.userId());
        assertFalse(result.created());
        assertEquals("http://uam:9010/api/v1/uam/internal/application-access/provision-user", seen.get().url().toString());
        assertEquals("s3cret", seen.get().headers().getFirst(ApplicationProvisioningConstants.SERVICE_TOKEN_HEADER));
    }

    @Test
    void reportsANewlyCreatedAccount() {
        var client = new ApplicationAccessProvisioningClient(respondingWith(HttpStatus.OK,
                "{\"success\":true,\"responseObject\":{\"userId\":\"u-2\",\"created\":true}}", new AtomicReference<>()), "t");

        assertTrue(client.provisionUser("Asha", "9876543210", "asha@example.com", "CUSTOMER", APP).created());
    }

    @Test
    void uamRejectionSurfacesItsReasonToTheReviewer() {
        var client = new ApplicationAccessProvisioningClient(respondingWith(HttpStatus.CONFLICT,
                "{\"success\":false,\"message\":\"This mobile number and email belong to different accounts\"}",
                new AtomicReference<>()), "t");

        var e = assertThrows(ProvisioningException.class,
                () -> client.provisionUser("Asha", "9876543210", "asha@example.com", "CUSTOMER", APP));
        assertTrue(e.getMessage().contains("belong to different accounts"));
    }

    /** A UAM stand-in that keeps the JSON body each request carried. */
    private static WebClient recordingBody(AtomicReference<String> body) {
        return WebClient.builder()
                .baseUrl("http://uam:9010/api/v1/uam")
                .exchangeFunction(request -> {
                    MockClientHttpRequest out = new MockClientHttpRequest(request.method(), request.url());
                    return request.body().insert(out, new BodyInserter.Context() {
                                @Override
                                public java.util.List<HttpMessageWriter<?>> messageWriters() {
                                    return ExchangeStrategies.withDefaults().messageWriters();
                                }

                                @Override
                                public java.util.Optional<ServerHttpRequest> serverRequest() {
                                    return java.util.Optional.empty();
                                }

                                @Override
                                public java.util.Map<String, Object> hints() {
                                    return java.util.Map.of();
                                }
                            })
                            .then(Mono.defer(out::getBodyAsString))
                            .doOnNext(body::set)
                            .thenReturn(ClientResponse.create(HttpStatus.OK)
                                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                                    .body("{\"success\":true,\"responseObject\":{\"userId\":\"u-1\",\"created\":true}}")
                                    .build());
                })
                .build();
    }

    @Test
    void theOrganizationIsSentInTheRequestBodyWhenKnown() throws Exception {
        AtomicReference<String> body = new AtomicReference<>();
        var client = new ApplicationAccessProvisioningClient(recordingBody(body), "t");

        client.provisionUser("Asha", "9876543210", "asha@example.com", "CUSTOMER", APP, " org-a ");

        var requestObject = new ObjectMapper().readTree(body.get()).path("requestObject");
        assertEquals("org-a", requestObject.path(ApplicationProvisioningConstants.TENANT_ID_FIELD).asText());
        assertEquals(APP, requestObject.path("applicationCode").asText());
    }

    @Test
    void noOrganizationFieldIsSentWhenTheSubmissionHasNone() throws Exception {
        AtomicReference<String> body = new AtomicReference<>();
        var client = new ApplicationAccessProvisioningClient(recordingBody(body), "t");

        client.provisionUser("Asha", "9876543210", "asha@example.com", "CUSTOMER", APP);
        assertFalse(new ObjectMapper().readTree(body.get()).path("requestObject").has(ApplicationProvisioningConstants.TENANT_ID_FIELD));

        client.provisionUser("Asha", "9876543210", "asha@example.com", "CUSTOMER", APP, "  ");
        assertFalse(new ObjectMapper().readTree(body.get()).path("requestObject").has(ApplicationProvisioningConstants.TENANT_ID_FIELD));
    }

    @Test
    void uamRefusingTheOrganizationSurfacesItsReason() {
        var client = new ApplicationAccessProvisioningClient(respondingWith(HttpStatus.CONFLICT,
                "{\"success\":false,\"message\":\"Organization org-a does not use the application PASUPU_KUMKUMA_MATRIMONY_APP\"}",
                new AtomicReference<>()), "t");

        var e = assertThrows(ProvisioningException.class,
                () -> client.provisionUser("Asha", "9876543210", "asha@example.com", "CUSTOMER", APP, "org-a"));
        assertTrue(e.getMessage().contains("does not use the application"));
    }

    @Test
    void aResponseWithoutAUserIdIsAFailureNotASuccess() {
        var client = new ApplicationAccessProvisioningClient(respondingWith(HttpStatus.OK,
                "{\"success\":true,\"responseObject\":{}}", new AtomicReference<>()), "t");

        assertThrows(ProvisioningException.class,
                () -> client.provisionUser("Asha", "9876543210", "asha@example.com", "CUSTOMER", APP));
    }
}
