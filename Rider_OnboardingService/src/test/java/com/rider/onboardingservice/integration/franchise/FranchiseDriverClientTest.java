package com.rider.onboardingservice.integration.franchise;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.onboardingservice.config.WebClientConfig;
import com.rider.onboardingservice.integration.provisioning.ProfileCreationException;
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
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Paths, headers, parsing and failure mapping of the Rider_FranchiseService driver endpoints. */
class FranchiseDriverClientTest {

    private static final String BASE = "http://franchise:9124/api/v1/franchise";
    private static final ObjectMapper JSON = new ObjectMapper();

    /** A Franchise stand-in that records the request and its JSON body, and answers with {@code status}/{@code json}. */
    private static ExchangeFunction answering(HttpStatus status, String json, AtomicReference<ClientRequest> seen,
                                              AtomicReference<String> body) {
        return request -> {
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
                    .then(Mono.defer(() -> out.getBodyAsString().defaultIfEmpty("")))
                    .doOnNext(body::set)
                    .thenReturn(ClientResponse.create(status)
                            .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                            .body(json)
                            .build());
        };
    }

    /** The client over the real {@code franchiseServiceWebClient} bean (service token header), with the exchange stubbed. */
    private static FranchiseDriverClient client(ExchangeFunction exchange) {
        WebClient bean = new WebClientConfig().franchiseServiceWebClient(BASE, "http://REALBOOM-FRANCHISESERVICE/api/v1/franchise",
                WebClient.builder(), "svc-token");
        return new FranchiseDriverClient(bean.mutate().exchangeFunction(exchange).build());
    }

    private static FranchiseDriverClient client(HttpStatus status, String json) {
        return client(answering(status, json, new AtomicReference<>(), new AtomicReference<>()));
    }

    @Test
    void franchiseOptionsAreAGetForTheOrganizationWithTheServiceToken() {
        AtomicReference<ClientRequest> seen = new AtomicReference<>();
        var franchise = client(answering(HttpStatus.OK, "{\"success\":true,\"responseObject\":["
                + "{\"franchiseId\":\"f-1\",\"code\":\"HYD1\",\"name\":\"Hyd One\",\"cityId\":\"c-1\",\"cityName\":\"Hyderabad\",\"ownerUserId\":\"secret\"},"
                + "{\"code\":\"NOID\"},"
                + "{\"franchiseId\":\"f-2\",\"code\":\"HYD2\",\"name\":\"Hyd Two\",\"cityId\":null}]}", seen, new AtomicReference<>()));

        List<FranchiseOption> options = franchise.driverFranchiseOptions("org-a");

        assertEquals(List.of(new FranchiseOption("f-1", "HYD1", "Hyd One", "c-1", "Hyderabad"),
                new FranchiseOption("f-2", "HYD2", "Hyd Two", null, null)), options);
        assertEquals("GET", seen.get().method().name());
        assertEquals(URI.create(BASE + "/internal/drivers/franchise-options?tenantId=org-a"), seen.get().url());
        assertEquals("svc-token", seen.get().headers().getFirst("X-Rider-Service-Token"));
    }

    @Test
    void aFranchiseLookUpReadsTheOwnerAndTreatsNotFoundAsAbsent() {
        AtomicReference<ClientRequest> seen = new AtomicReference<>();
        var franchise = client(answering(HttpStatus.OK, "{\"success\":true,\"responseObject\":{\"found\":true,"
                + "\"franchiseId\":\"f-1\",\"code\":\"HYD1\",\"name\":\"Hyd One\",\"ownerUserId\":\"owner-1\"}}", seen, new AtomicReference<>()));

        assertEquals(Optional.of(new DriverFranchise("f-1", "HYD1", "Hyd One", "owner-1")), franchise.driverFranchise("org-a", "f-1"));
        assertEquals(URI.create(BASE + "/internal/drivers/franchises/f-1?tenantId=org-a"), seen.get().url());
        assertEquals("svc-token", seen.get().headers().getFirst("X-Rider-Service-Token"));

        assertTrue(client(HttpStatus.OK, "{\"success\":true,\"responseObject\":{\"found\":false}}")
                .driverFranchise("org-a", "f-9").isEmpty());
        assertTrue(client(HttpStatus.NOT_FOUND, "{\"success\":false}").driverFranchise("org-a", "f-9").isEmpty());
    }

    @Test
    void anOutageOrAPlatformFaultIsNeverReadAsNoFranchise() {
        assertThrows(DownstreamUnavailableException.class,
                () -> client(HttpStatus.INTERNAL_SERVER_ERROR, "{}").driverFranchise("org-a", "f-1"));
        assertThrows(DownstreamUnavailableException.class,
                () -> client(HttpStatus.UNAUTHORIZED, "{}").driverFranchise("org-a", "f-1"));
        assertThrows(DownstreamUnavailableException.class,
                () -> client(HttpStatus.UNAUTHORIZED, "{}").driverFranchiseOptions("org-a"));
        assertThrows(DownstreamUnavailableException.class,
                () -> client(HttpStatus.OK, "{\"success\":false,\"message\":\"x\"}").driverFranchiseOptions("org-a"));
        assertThrows(DownstreamUnavailableException.class,
                () -> client(HttpStatus.INTERNAL_SERVER_ERROR, "{}").driverFranchiseOptions("org-a"));
    }

    @Test
    void theMembershipIsPostedForTheOrganizationHeaderWithTheDriversDetails() throws Exception {
        AtomicReference<ClientRequest> seen = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        var franchise = client(answering(HttpStatus.CREATED, "{\"success\":true,\"responseObject\":"
                + "{\"memberId\":\"m-1\",\"franchiseId\":\"f-1\",\"userId\":\"u-1\",\"created\":true}}", seen, body));

        DriverMembership membership = franchise.addDriverMembership("org-a", "u-1", "f-1", "Ravi", "+917396322497", "r@x.com");

        assertEquals(new DriverMembership("m-1", "f-1", "u-1", true), membership);
        assertEquals("POST", seen.get().method().name());
        assertEquals(URI.create(BASE + "/internal/drivers/memberships"), seen.get().url());
        assertEquals("org-a", seen.get().headers().getFirst("X-Tenant-Id"));
        assertEquals("svc-token", seen.get().headers().getFirst("X-Rider-Service-Token"));
        JsonNode sent = JSON.readTree(body.get());
        assertEquals("u-1", sent.path("userId").asText());
        assertEquals("f-1", sent.path("franchiseId").asText());
        assertEquals("Ravi", sent.path("name").asText());
        assertEquals("+917396322497", sent.path("phone").asText());
        assertEquals("r@x.com", sent.path("email").asText());
    }

    @Test
    void aRepeatedMembershipAnswersTheExistingOne() {
        DriverMembership again = client(HttpStatus.OK, "{\"success\":true,\"responseObject\":"
                + "{\"memberId\":\"m-1\",\"franchiseId\":\"f-1\",\"userId\":\"u-1\",\"created\":false}}")
                .addDriverMembership("org-a", "u-1", "f-1", "Ravi", "+91", "e");

        assertFalse(again.created());
    }

    @Test
    void everyMembershipFailureKeepsTheUserIdWithAClearReason() {
        ProfileCreationException other = assertThrows(ProfileCreationException.class,
                () -> client(HttpStatus.CONFLICT, "{\"success\":false}").addDriverMembership("org-a", "u-1", "f-1", "n", "p", "e"));
        assertEquals("u-1", other.getUserId());
        assertEquals(FranchiseClientConstants.MSG_MEMBERSHIP_OTHER_FRANCHISE, other.getMessage());

        for (HttpStatus status : List.of(HttpStatus.BAD_REQUEST, HttpStatus.NOT_FOUND)) {
            ProfileCreationException gone = assertThrows(ProfileCreationException.class,
                    () -> client(status, "{}").addDriverMembership("org-a", "u-2", "f-1", "n", "p", "e"));
            assertEquals("u-2", gone.getUserId());
            assertEquals(FranchiseClientConstants.MSG_MEMBERSHIP_FRANCHISE_UNAVAILABLE, gone.getMessage());
        }

        for (HttpStatus status : List.of(HttpStatus.INTERNAL_SERVER_ERROR, HttpStatus.UNAUTHORIZED)) {
            ProfileCreationException down = assertThrows(ProfileCreationException.class,
                    () -> client(status, "{}").addDriverMembership("org-a", "u-3", "f-1", "n", "p", "e"));
            assertEquals("u-3", down.getUserId());
            assertEquals(FranchiseClientConstants.MSG_MEMBERSHIP_UNREACHABLE, down.getMessage());
        }

        ProfileCreationException refused = assertThrows(ProfileCreationException.class,
                () -> client(HttpStatus.OK, "{\"success\":false}").addDriverMembership("org-a", "u-4", "f-1", "n", "p", "e"));
        assertEquals(FranchiseClientConstants.MSG_MEMBERSHIP_UNREACHABLE, refused.getMessage());
    }

    @Test
    void anUnreachableFranchiseFailsTheMembershipWithTheUserId() {
        ExchangeFunction unreachable = request -> Mono.error(new WebClientRequestException(
                new java.net.ConnectException("refused"), request.method(), request.url(), request.headers()));

        ProfileCreationException e = assertThrows(ProfileCreationException.class,
                () -> client(unreachable).addDriverMembership("org-a", "u-5", "f-1", "n", "p", "e"));
        assertEquals("u-5", e.getUserId());
        assertEquals(FranchiseClientConstants.MSG_MEMBERSHIP_UNREACHABLE, e.getMessage());
    }
}
