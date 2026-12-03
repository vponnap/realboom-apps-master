package com.rider.rideservice.client;


import com.rider.rideservice.shared.Money;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.ResilientCaller;
import com.rider.rideservice.client.dto.SaleSplitDtos.SplitRequest;
import com.rider.rideservice.config.DownstreamResilienceProperties;
import com.rider.rideservice.config.OperatorClientConfig;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import reactor.netty.http.client.HttpClient;

/** The sale-split call on the wire: path, body and token; no plan as empty; any other error as unavailable. */
class SaleSplitClientTest {

    private static final SplitRequest RIDE = SplitRequest.on("org-a", null, "BESTRIDE_RIDER_APP", "VJW", new Money("INR", new BigDecimal("100.00")),
            LocalDate.parse("2026-11-08"));

    private MockWebServer server;
    private SaleSplitClient client;

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        DownstreamResilienceProperties limits = new DownstreamResilienceProperties();
        limits.getFranchise().setMaxAttempts(1);
        ExchangeFilterFunction none = (request, next) -> next.exchange(request);
        client = new SaleSplitClient(new OperatorClientConfig().franchiseServiceWebClient(HttpClient.create(), none,
                server.url("/").toString(), "token-1"), new ResilientCaller("franchise-service", limits.getFranchise().toProfile()));
    }

    @AfterEach
    void tearDown() throws IOException {
        server.shutdown();
    }

    @Test
    void postsTheRideAndReadsTheShares() throws InterruptedException {
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody(
                "{\"success\":true,\"responseObject\":{\"planId\":\"p1\",\"planVersion\":2,\"scopeLevel\":\"PLATFORM\",\"gross\":100.00,"
                        + "\"gst\":0,\"shares\":[],\"platformFee\":10.00,\"providerShare\":90.00}}"));

        var answer = client.split(RIDE).orElseThrow();

        assertThat(answer.providerShare().value()).isEqualByComparingTo("90.00");
        assertThat(answer.platformFee()).isEqualTo(new Money("INR", new BigDecimal("10.00")));
        assertThat(answer.planId()).isEqualTo("p1");
        RecordedRequest sent = server.takeRequest();
        assertThat(sent.getPath()).isEqualTo("/api/v1/franchise/internal/sales/splits");
        assertThat(sent.getHeader("X-Rider-Service-Token")).isEqualTo("token-1");
        assertThat(sent.getBody().readUtf8()).contains("\"requestObject\"").contains("\"tenantId\":\"org-a\"")
                .contains("\"vertical\":\"BESTRIDE_RIDER_APP\"").contains("\"gross\":{\"code\":\"INR\",\"value\":100.00}").contains("\"occurredOn\":\"2026-11-08\"");
    }

    @Test
    void noPlanInForceIsEmpty() {
        server.enqueue(new MockResponse().setResponseCode(404).setHeader("Content-Type", "application/json").setBody("{\"success\":false}"));

        assertThat(client.split(RIDE)).isEmpty();
    }

    @Test
    void anyOtherErrorIsUnavailable() {
        server.enqueue(new MockResponse().setResponseCode(401));
        assertThatThrownBy(() -> client.split(RIDE)).isInstanceOf(DownstreamUnavailableException.class);
    }
}
