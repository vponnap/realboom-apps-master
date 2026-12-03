package com.rider.customerservice.client;

import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import com.rider.customerservice.client.dto.DmsDocumentResponse;
import com.rider.customerservice.shared.exception.DmsIntegrationException;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Success-shape and non-retryable error branches of the DMS, Payment, UAM and Ride clients (real HTTP, no network). */
class DownstreamClientErrorBranchTest {

    private MockWebServer server;
    private WebClient webClient;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        webClient = WebClient.builder().baseUrl(server.url("/api").toString()).build();
    }

    @AfterEach
    void tearDown() throws Exception {
        server.shutdown();
    }

    private static ResilientCaller caller() {
        return new ResilientCaller("t", ResilienceProfile.defaults()
                .withCallTimeout(Duration.ofSeconds(2)).withMaxAttempts(1)
                .withBreaker(100, 50, 99f, Duration.ofSeconds(30)));
    }

    private static MockResponse json(String body) {
        return new MockResponse().setHeader("Content-Type", "application/json").setBody(body);
    }

    private static MockMultipartFile png(String originalName) {
        return new MockMultipartFile("file", originalName, "image/png", new byte[]{1, 2, 3});
    }

    // ---- DMS ----

    @Test
    void dmsUpload_success_sendsIdentityHeadersAndFallbackFilename() throws Exception {
        server.enqueue(json("{\"responseObject\":{\"id\":\"d1\",\"ownerId\":\"c1\",\"status\":\"CLEAN\"}}"));
        DmsDocumentResponse doc = new DmsServiceClient(webClient, caller()).uploadProfilePhoto("c1", png(""));
        assertThat(doc.id()).isEqualTo("d1");
        RecordedRequest req = server.takeRequest();
        assertThat(req.getHeader("X-User-Id")).isEqualTo("c1");
        assertThat(req.getHeader("X-User-Role")).isEqualTo("CUSTOMER");
        assertThat(req.getBody().readUtf8()).contains("category").contains("ownerId");
    }

    @Test
    void dmsUpload_emptyOrMissingFileIsRejectedBeforeAnyCall() {
        DmsServiceClient client = new DmsServiceClient(webClient, caller());
        assertThatThrownBy(() -> client.uploadProfilePhoto("c1", null)).isInstanceOf(DmsIntegrationException.class);
        assertThatThrownBy(() -> client.uploadProfilePhoto("c1", new MockMultipartFile("file", "a.png", "image/png", new byte[0])))
                .isInstanceOf(DmsIntegrationException.class);
        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    void dmsUpload_emptyBodyAndRejectionAreIntegrationErrors() {
        DmsServiceClient client = new DmsServiceClient(webClient, caller());
        server.enqueue(json("{\"responseObject\":null}"));
        assertThatThrownBy(() -> client.uploadProfilePhoto("c1", png("a.png")))
                .isInstanceOf(DmsIntegrationException.class).hasMessageContaining("empty response");

        server.enqueue(new MockResponse().setResponseCode(400).setBody("bad file"));
        assertThatThrownBy(() -> client.uploadProfilePhoto("c1", png("a.png")))
                .isInstanceOf(DmsIntegrationException.class).hasMessageContaining("bad file");
    }

    @Test
    void dmsList_nullBodyIsEmpty_andRejectionIsIntegrationError() {
        DmsServiceClient client = new DmsServiceClient(webClient, caller());
        server.enqueue(json("{\"responseObject\":null}"));
        assertThat(client.listProfilePhotos("c1")).isEmpty();

        server.enqueue(new MockResponse().setResponseCode(404));
        assertThatThrownBy(() -> client.listProfilePhotos("c1"))
                .isInstanceOf(DmsIntegrationException.class).hasMessageContaining("rejected");
    }

    // ---- Ride ----

    @Test
    void ride_emptyObjectAndRejectionsAreIntegrationErrors() {
        RideServiceClient client = new RideServiceClient(webClient, caller());
        server.enqueue(json("{\"status\":true,\"object\":null}"));
        assertThatThrownBy(() -> client.hasActiveRide("c1"))
                .isInstanceOf(RideServiceClient.RideServiceIntegrationException.class).hasMessageContaining("empty");

        server.enqueue(new MockResponse().setResponseCode(500).setBody("boom"));
        assertThatThrownBy(() -> client.hasActiveRide("c1")).isInstanceOf(RuntimeException.class);

        server.enqueue(new MockResponse().setResponseCode(404).setBody("no ride"));
        assertThatThrownBy(() -> client.getRide("r1", "Bearer x"))
                .isInstanceOf(RideServiceClient.RideServiceIntegrationException.class).hasMessageContaining("no ride");

        server.enqueue(new MockResponse().setResponseCode(404));
        assertThatThrownBy(() -> client.getRide("r1", null))
                .isInstanceOf(RideServiceClient.RideServiceIntegrationException.class).hasMessageContaining("Not Found");
    }

    @Test
    void ride_getRideForwardsAuthorization() throws Exception {
        RideServiceClient client = new RideServiceClient(webClient, caller());
        server.enqueue(json("{\"id\":\"r1\",\"status\":\"COMPLETED\"}"));
        assertThat(client.getRide("r1", "Bearer tok").id()).isEqualTo("r1");
        assertThat(server.takeRequest().getHeader("Authorization")).isEqualTo("Bearer tok");
    }

    @Test
    void ride_findRide_unknownRideIsEmpty_otherRejectionsStayErrors() throws Exception {
        RideServiceClient client = new RideServiceClient(webClient, caller());
        server.enqueue(json("{\"id\":\"r1\",\"status\":\"CLOSED\",\"driverId\":\"d1\",\"customerId\":\"c1\"}"));
        assertThat(client.findRide("r1", "Bearer tok")).get().extracting(r -> r.driverId()).isEqualTo("d1");
        assertThat(server.takeRequest().getHeader("Authorization")).isEqualTo("Bearer tok");

        server.enqueue(new MockResponse().setResponseCode(404));
        assertThat(client.findRide("r1", "Bearer tok")).isEmpty();

        server.enqueue(new MockResponse().setResponseCode(403).setBody("nope"));
        assertThatThrownBy(() -> client.findRide("r1", "Bearer tok"))
                .isInstanceOf(RideServiceClient.RideServiceIntegrationException.class).hasMessageContaining("nope");

        server.enqueue(json(""));
        assertThatThrownBy(() -> client.findRide("r1", null))
                .isInstanceOf(RideServiceClient.RideServiceIntegrationException.class).hasMessageContaining("empty");
    }

    // ---- UAM ----

    @Test
    void uam_blankHeaderSkipsCall_andMissingObjectIsEmpty() {
        UamServiceClient client = new UamServiceClient(webClient, caller());
        assertThat(client.fetchMyAccount(null)).isEmpty();
        assertThat(client.fetchMyAccount("  ")).isEmpty();
        assertThat(server.getRequestCount()).isZero();

        server.enqueue(json("{}"));
        assertThat(client.fetchMyAccount("Bearer x")).isEmpty();
        server.enqueue(json("{\"responseObject\":null}"));
        assertThat(client.fetchMyAccount("Bearer x")).isEmpty();
    }

    @Test
    void uam_usernameFallbackAndStringPhone() {
        UamServiceClient client = new UamServiceClient(webClient, caller());
        server.enqueue(json("{\"responseObject\":{\"userName\":\"asha\",\"email\":\"\",\"phoneNumber\":\"9876543210\"}}"));
        Optional<UamServiceClient.UamAccount> a = client.fetchMyAccount("Bearer x");
        assertThat(a).contains(new UamServiceClient.UamAccount("asha", null, "9876543210"));

        server.enqueue(json("{\"responseObject\":{\"fullName\":{\"firstName\":\"A\"}}}"));
        assertThat(client.fetchMyAccount("Bearer x").orElseThrow().name()).isEqualTo("A");
    }

    @Test
    void uam_serverErrorDegradesToEmpty() {
        UamServiceClient client = new UamServiceClient(webClient, caller());
        server.enqueue(new MockResponse().setResponseCode(500));
        assertThat(client.fetchMyAccount("Bearer x")).isEmpty();
    }
}
