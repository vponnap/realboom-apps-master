package com.rider.customerservice.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.ResilientCaller;
import com.rider.customerservice.config.DownstreamResilienceProperties;
import java.io.IOException;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

/** Detaching a deleted account from its demand votes: the call on the wire, and every failure as unavailable. */
class FranchiseServiceClientTest {

    private MockWebServer server;
    private FranchiseServiceClient client;

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        DownstreamResilienceProperties.Downstream limits = new DownstreamResilienceProperties().getFranchise();
        limits.setMaxAttempts(1);
        client = new FranchiseServiceClient(WebClient.create(server.url("/").toString()),
                new ResilientCaller("franchise-service", limits.toProfile()));
    }

    @AfterEach
    void tearDown() throws IOException {
        server.shutdown();
    }

    @Test
    void postsTheAccountToTheErasureEndpoint() throws InterruptedException {
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"success\":true,\"responseObject\":{\"erased\":2}}"));

        client.eraseDemandVotes("u1");

        RecordedRequest sent = server.takeRequest();
        assertThat(sent.getMethod()).isEqualTo("POST");
        assertThat(sent.getPath()).isEqualTo("/demand-votes/erasures");
        assertThat(sent.getBody().readUtf8()).isEqualTo("{\"requestObject\":{\"userId\":\"u1\"}}");
    }

    @Test
    void aRefusalOrAnOutageIsUnavailable() {
        server.enqueue(new MockResponse().setResponseCode(401));
        assertThatThrownBy(() -> client.eraseDemandVotes("u1")).isInstanceOf(DownstreamUnavailableException.class);

        server.enqueue(new MockResponse().setResponseCode(503));
        assertThatThrownBy(() -> client.eraseDemandVotes("u1")).isInstanceOf(DownstreamUnavailableException.class);
    }
}
