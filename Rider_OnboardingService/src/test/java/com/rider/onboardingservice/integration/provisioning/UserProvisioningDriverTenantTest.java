package com.rider.onboardingservice.integration.provisioning;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.codec.HttpMessageWriter;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.mock.http.client.reactive.MockClientHttpRequest;
import org.springframework.web.reactive.function.BodyInserter;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/** The driver profile is stamped with the submission's organization and carries the optional UPI id. */
class UserProvisioningDriverTenantTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static UserProvisioningClient dispatch(AtomicReference<ClientRequest> seen, AtomicReference<String> body,
                                                   HttpStatus status, String responseBody) {
        WebClient web = WebClient.builder()
                .baseUrl("http://dispatch:9012/api")
                .exchangeFunction(request -> {
                    seen.set(request);
                    MockClientHttpRequest out = new MockClientHttpRequest(request.method(), request.url());
                    return request.body().insert(out, new BodyInserter.Context() {
                                @Override
                                public List<HttpMessageWriter<?>> messageWriters() {
                                    return ExchangeStrategies.withDefaults().messageWriters();
                                }

                                @Override
                                public Optional<ServerHttpRequest> serverRequest() {
                                    return Optional.empty();
                                }

                                @Override
                                public Map<String, Object> hints() {
                                    return Map.of();
                                }
                            })
                            .then(Mono.defer(out::getBodyAsString))
                            .doOnNext(body::set)
                            .thenReturn(ClientResponse.create(status)
                                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                                    .body(responseBody)
                                    .build());
                })
                .build();
        return new UserProvisioningClient(mock(WebClient.class), mock(WebClient.class), web);
    }

    private static DriverProfileDetails withUpi(String upiId) {
        return new DriverProfileDetails(null,
                new DriverProfileDetails.PayoutAccount("Ravi Kumar", "123456789012", "HDFC0001234", null, upiId));
    }

    @Test
    void theOrganizationGoesInTheTenantHeaderAndTheUpiIdInThePayoutAccount() throws Exception {
        AtomicReference<ClientRequest> seen = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();

        dispatch(seen, body, HttpStatus.CREATED, "{}").createDriverProfile("d-1", "Ravi", "+917396322497", "r@x.com",
                "AUTO", "AP09X1234", withUpi("ravi@okhdfc"), " org-a ");

        assertEquals("org-a", seen.get().headers().getFirst("X-Tenant-Id"));
        JsonNode payout = JSON.readTree(body.get()).path("payoutAccount");
        assertEquals("ravi@okhdfc", payout.path("upiId").asText());
    }

    @Test
    void noOrganizationSendsNoTenantHeaderAndABlankUpiIdIsLeftOut() throws Exception {
        AtomicReference<ClientRequest> seen = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();

        dispatch(seen, body, HttpStatus.CREATED, "{}").createDriverProfile("d-1", "Ravi", "+917396322497", "r@x.com",
                "AUTO", "AP09X1234", withUpi(" "), null);
        assertNull(seen.get().headers().getFirst("X-Tenant-Id"));
        assertFalse(JSON.readTree(body.get()).path("payoutAccount").has("upiId"));

        dispatch(seen, body, HttpStatus.CREATED, "{}").createDriverProfile("d-1", "Ravi", "+917396322497", "r@x.com",
                "AUTO", "AP09X1234", DriverProfileDetails.NONE, "  ");
        assertNull(seen.get().headers().getFirst("X-Tenant-Id"));
    }

    @Test
    void theUpiIdEchoedInARefusalIsMaskedAndNeverPrinted() {
        ProfileCreationException e = assertThrows(ProfileCreationException.class,
                () -> dispatch(new AtomicReference<>(), new AtomicReference<>(), HttpStatus.BAD_REQUEST,
                        "{\"message\":\"upiId ravi@okhdfc is not allowed\"}")
                        .createDriverProfile("d-1", "Ravi", "+91", "e", "AUTO", "X", withUpi("ravi@okhdfc"), "org-a"));

        assertEquals("d-1", e.getUserId());
        assertFalse(e.getMessage().contains("ravi@okhdfc"));
        assertFalse(withUpi("ravi@okhdfc").payoutAccount().toString().contains("ravi@okhdfc"));
        assertTrue(new DriverProfileDetails.PayoutAccount("A", "1", "I", null).toString().contains("upiId=null"));
    }
}
