package com.rider.rideservice.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.ResilientCaller;
import com.rider.rideservice.client.dto.OperatorLookups.OperatorAnswer;
import com.rider.rideservice.config.DownstreamResilienceProperties;
import com.rider.rideservice.config.OperatorClientConfig;
import java.io.IOException;
import java.util.Optional;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import reactor.netty.http.client.HttpClient;

/** The UAM and franchise-service lookups on the wire: paths, the service token, the answers, and every error as a 503. */
class OperatorLookupClientTest {

    private static final String TOKEN = "service-token-1";

    private MockWebServer uam;
    private MockWebServer franchise;
    private OperatorLookupClient client;

    @BeforeEach
    void setUp() throws IOException {
        uam = new MockWebServer();
        franchise = new MockWebServer();
        uam.start();
        franchise.start();
        OperatorClientConfig config = new OperatorClientConfig();
        ExchangeFilterFunction none = (request, next) -> next.exchange(request);
        DownstreamResilienceProperties limits = new DownstreamResilienceProperties();
        limits.getUam().setMaxAttempts(1);
        limits.getFranchise().setMaxAttempts(1);
        client = new OperatorLookupClient(
                config.uamServiceWebClient(HttpClient.create(), none, uam.url("/").toString(), TOKEN),
                new ResilientCaller("uam-service", limits.getUam().toProfile()),
                config.franchiseServiceWebClient(HttpClient.create(), none, franchise.url("/").toString(), TOKEN),
                new ResilientCaller("franchise-service", limits.getFranchise().toProfile()));
    }

    @AfterEach
    void tearDown() throws IOException {
        uam.shutdown();
        franchise.shutdown();
    }

    private static MockResponse json(int status, String body) {
        return new MockResponse().setResponseCode(status).setHeader("Content-Type", "application/json").setBody(body);
    }

    @Test
    void readsTheOrganizationsModelWithTheServiceToken() throws InterruptedException {
        uam.enqueue(json(200, "{\"success\":true,\"responseObject\":{\"organizationId\":\"org-a\",\"date\":\"2026-11-08\",\"model\":\"FRANCHISE\"}}"));

        assertThat(client.operatingModel("org-a")).contains("FRANCHISE");

        RecordedRequest sent = uam.takeRequest();
        assertThat(sent.getMethod()).isEqualTo("GET");
        assertThat(sent.getPath()).isEqualTo("/api/v1/uam/internal/organizations/org-a/operating-model");
        assertThat(sent.getHeader("X-Rider-Service-Token")).isEqualTo(TOKEN);
    }

    @Test
    void readsTheOrganizationsTimeZoneFromTheSameAnswer() {
        uam.enqueue(json(200, "{\"success\":true,\"responseObject\":{\"organizationId\":\"org-a\",\"model\":\"FRANCHISE\",\"timeZone\":\"Asia/Dubai\"}}"));
        assertThat(client.organizationTimeZone("org-a")).contains("Asia/Dubai");

        // An older UAM names no zone; an unknown organization has none.
        uam.enqueue(json(200, "{\"success\":true,\"responseObject\":{\"organizationId\":\"org-a\",\"model\":\"DIRECT\"}}"));
        assertThat(client.organizationTimeZone("org-a")).isEmpty();
        uam.enqueue(json(404, "{\"success\":false}"));
        assertThat(client.organizationTimeZone("org-x")).isEmpty();
    }

    @Test
    void sendsThePickupPointAndLeavesOutAMissingPlace() throws InterruptedException {
        franchise.enqueue(json(200, "{\"success\":true,\"responseObject\":{\"covered\":true,\"franchiseId\":\"f-w\",\"code\":\"RBM-00007\",\"heldLocationId\":\"loc-w\"}}"));
        assertThat(client.coveringFranchise("org-a", "BESTRIDE_RIDER_APP", "loc-vjw", 16.51, 80.62)).isPresent();
        assertThat(franchise.takeRequest().getPath()).isEqualTo(
                "/api/v1/franchise/internal/operator?tenantId=org-a&applicationCode=BESTRIDE_RIDER_APP&locationId=loc-vjw&lat=16.51&lng=80.62");

        franchise.enqueue(json(200, "{\"success\":true,\"responseObject\":{\"covered\":false}}"));
        assertThat(client.coveringFranchise("org-a", "BESTRIDE_RIDER_APP", null, 16.3, 80.4)).isEmpty();
        assertThat(franchise.takeRequest().getPath()).isEqualTo(
                "/api/v1/franchise/internal/operator?tenantId=org-a&applicationCode=BESTRIDE_RIDER_APP&lat=16.3&lng=80.4");
    }

    @Test
    void anOrganizationUamDoesNotKnowHasNoModel() {
        uam.enqueue(json(404, "{\"success\":false,\"message\":\"Organization not found\"}"));

        assertThat(client.operatingModel("org-x")).isEmpty();
    }

    @Test
    void anyOtherUamErrorIsUnavailableNotA500() {
        uam.enqueue(json(401, "{\"success\":false}"));
        assertThatThrownBy(() -> client.operatingModel("org-a")).isInstanceOf(DownstreamUnavailableException.class);

        uam.enqueue(json(503, "{}"));
        assertThatThrownBy(() -> client.operatingModel("org-a")).isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void readsTheCoveringFranchiseWithItsQuery() throws InterruptedException {
        franchise.enqueue(json(200, "{\"success\":true,\"responseObject\":{\"covered\":true,\"franchiseId\":\"f-1\",\"code\":\"RBM-00001\",\"heldLocationId\":\"loc-d\"}}"));

        Optional<OperatorAnswer> answer = client.coveringFranchise("org-a", "BESTRIDE_RIDER_APP", "loc-vjw");

        assertThat(answer).contains(new OperatorAnswer(true, "f-1", "RBM-00001", "loc-d"));
        RecordedRequest sent = franchise.takeRequest();
        assertThat(sent.getPath()).isEqualTo("/api/v1/franchise/internal/operator?tenantId=org-a&applicationCode=BESTRIDE_RIDER_APP&locationId=loc-vjw");
        assertThat(sent.getHeader("X-Rider-Service-Token")).isEqualTo(TOKEN);
    }

    @Test
    void anUncoveredPlaceHasNoFranchise() {
        franchise.enqueue(json(200, "{\"success\":true,\"responseObject\":{\"covered\":false}}"));

        assertThat(client.coveringFranchise("org-a", "BESTRIDE_RIDER_APP", "loc-x")).isEmpty();
    }

    @Test
    void aFranchiseServiceErrorIsUnavailable() {
        franchise.enqueue(json(400, "{\"success\":false,\"message\":\"Place is required\"}"));
        assertThatThrownBy(() -> client.coveringFranchise("org-a", "BESTRIDE_RIDER_APP", "loc-x"))
                .isInstanceOf(DownstreamUnavailableException.class);

        franchise.enqueue(json(500, "{}"));
        assertThatThrownBy(() -> client.coveringFranchise("org-a", "BESTRIDE_RIDER_APP", "loc-x"))
                .isInstanceOf(DownstreamUnavailableException.class);
    }
}
