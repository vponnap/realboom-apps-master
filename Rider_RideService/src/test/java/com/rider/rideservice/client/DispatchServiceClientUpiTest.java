package com.rider.rideservice.client;

import static org.assertj.core.api.Assertions.assertThat;

import com.railcab.resilient.ResilientCaller;
import com.rider.rideservice.config.DownstreamResilienceProperties;
import com.rider.rideservice.config.WebClientConfig;
import java.io.IOException;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import reactor.netty.http.client.HttpClient;

/** The driver's UPI id from Dispatch's internal API: service token and the ride's organization; no id or a 4xx is empty. */
class DispatchServiceClientUpiTest {

    private MockWebServer server;
    private DispatchServiceClient client;

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        DownstreamResilienceProperties limits = new DownstreamResilienceProperties();
        limits.getDispatch().setMaxAttempts(1);
        ExchangeFilterFunction none = (request, next) -> next.exchange(request);
        client = new DispatchServiceClient(new WebClientConfig().dispatchServiceWebClient(HttpClient.create(), none,
                server.url("/api/v1").toString()), new ResilientCaller("dispatch-service", limits.getDispatch().toProfile()), "token-1");
    }

    @AfterEach
    void tearDown() throws IOException {
        server.shutdown();
    }

    @Test
    void readsTheUpiIdWithTheServiceTokenAndTheOrganization() throws InterruptedException {
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"driverId\":\"drv-1\",\"upiId\":\"ravi@okbank\"}"));

        assertThat(client.getDriverUpiId("drv-1", "org-a")).contains("ravi@okbank");

        RecordedRequest sent = server.takeRequest();
        assertThat(sent.getPath()).isEqualTo("/api/v1/internal/drivers/drv-1/upi-id");
        assertThat(sent.getHeader("X-Rider-Service-Token")).isEqualTo("token-1");
        assertThat(sent.getHeader("X-Tenant-Id")).isEqualTo("org-a");
    }

    @Test
    void noUpiIdOrAnUnknownDriverIsEmpty() {
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"driverId\":\"drv-1\",\"upiId\":null}"));
        assertThat(client.getDriverUpiId("drv-1", "org-a")).isEmpty();
        server.enqueue(new MockResponse().setResponseCode(404));
        assertThat(client.getDriverUpiId("drv-1", "org-a")).isEmpty();
    }

    @Test
    void withoutTokenOrOrganizationNoHeadersAreSent() throws InterruptedException {
        DownstreamResilienceProperties limits = new DownstreamResilienceProperties();
        ExchangeFilterFunction none = (request, next) -> next.exchange(request);
        DispatchServiceClient bare = new DispatchServiceClient(new WebClientConfig().dispatchServiceWebClient(HttpClient.create(),
                none, server.url("/api/v1").toString()), new ResilientCaller("dispatch-service", limits.getDispatch().toProfile()));
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody("{}"));

        assertThat(bare.getDriverUpiId("drv-1", null)).isEmpty();
        RecordedRequest sent = server.takeRequest();
        assertThat(sent.getHeader("X-Rider-Service-Token")).isNull();
        assertThat(sent.getHeader("X-Tenant-Id")).isNull();
    }
}
