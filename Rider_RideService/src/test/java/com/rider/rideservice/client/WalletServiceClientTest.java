package com.rider.rideservice.client;


import com.rider.rideservice.shared.Money;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.ResilientCaller;
import com.rider.rideservice.client.dto.WalletRideSettlementRequest;
import com.rider.rideservice.config.DownstreamResilienceProperties;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WalletServiceClientTest {

    private static final WalletRideSettlementRequest BODY = new WalletRideSettlementRequest("c1", "d1", "APP", new Money("INR", new java.math.BigDecimal("100.00")),
            new Money("INR", new java.math.BigDecimal("10.00")), "RIDE", "r1", "Ride r1");

    private MockWebServer server;
    private WalletServiceClient client;

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        DownstreamResilienceProperties.Downstream limits = new DownstreamResilienceProperties().getWallet();
        limits.setMaxAttempts(1);
        client = new WalletServiceClient(WebClient.create(server.url("/").toString()),
                new ResilientCaller("wallet-service", limits.toProfile()), new ObjectMapper());
    }

    @AfterEach
    void tearDown() throws IOException {
        server.shutdown();
    }

    @Test
    void sendsTheKeyAndTheRidesOrganization() throws InterruptedException {
        server.enqueue(new MockResponse().setResponseCode(200));

        client.settleRide("org-a", BODY, "ride-settlement:r1");

        RecordedRequest sent = server.takeRequest();
        assertThat(sent.getPath()).isEqualTo("/ride-settlements");
        assertThat(sent.getHeader("Idempotency-Key")).isEqualTo("ride-settlement:r1");
        assertThat(sent.getHeader("X-Tenant-Id")).isEqualTo("org-a");
    }

    @Test
    void aRideWithNoOrganizationSendsNone() throws InterruptedException {
        server.enqueue(new MockResponse().setResponseCode(200));

        client.settleRide(null, BODY, "k");

        assertThat(server.takeRequest().getHeader("X-Tenant-Id")).isNull();
    }

    @Test
    void aRefusalCarriesTheWalletsErrorCode() {
        server.enqueue(new MockResponse().setResponseCode(409).setHeader("Content-Type", "application/json")
                .setBody("{\"errorCode\":\"INSUFFICIENT_BALANCE\",\"message\":\"no\"}"));

        assertThatThrownBy(() -> client.settleRide("org-a", BODY, "k"))
                .isInstanceOfSatisfying(WalletRejectedException.class,
                        e -> assertThat(e.errorCode()).isEqualTo("INSUFFICIENT_BALANCE"));
    }

    @Test
    void aRefusalWithoutJsonHasNoCode() {
        server.enqueue(new MockResponse().setResponseCode(401).setBody("nope"));

        assertThatThrownBy(() -> client.settleRide("org-a", BODY, "k"))
                .isInstanceOfSatisfying(WalletRejectedException.class, e -> assertThat(e.errorCode()).isNull());
    }

    @Test
    void anOutageIsNotARefusal() {
        server.enqueue(new MockResponse().setResponseCode(503));

        assertThatThrownBy(() -> client.settleRide("org-a", BODY, "k")).isInstanceOf(DownstreamUnavailableException.class);
    }
}
