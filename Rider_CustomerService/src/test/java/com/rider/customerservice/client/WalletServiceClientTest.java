package com.rider.customerservice.client;



import java.math.BigDecimal;
import com.rider.customerservice.shared.money.Money;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.ResilientCaller;
import com.rider.customerservice.client.dto.WalletGrantRequest;
import com.rider.customerservice.config.DownstreamResilienceProperties;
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

    private static final WalletGrantRequest BODY = new WalletGrantRequest("c1", "APP", Money.of(new BigDecimal("1000"), "INR"), "why",
            "WELCOME_CREDITS", "c1");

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
    void sendsTheKeyAndTheCustomersOrganization() throws InterruptedException {
        server.enqueue(new MockResponse().setResponseCode(200));

        client.grant("org-a", BODY, "welcome-credits:c1");

        RecordedRequest sent = server.takeRequest();
        assertThat(sent.getPath()).isEqualTo("/grants");
        assertThat(sent.getHeader("Idempotency-Key")).isEqualTo("welcome-credits:c1");
        assertThat(sent.getHeader("X-Tenant-Id")).isEqualTo("org-a");
    }

    @Test
    void aCustomerWithNoOrganizationSendsNone() throws InterruptedException {
        server.enqueue(new MockResponse().setResponseCode(200));

        client.grant(null, BODY, "k");

        assertThat(server.takeRequest().getHeader("X-Tenant-Id")).isNull();
    }

    @Test
    void aRefusalCarriesTheWalletsErrorCode() {
        server.enqueue(new MockResponse().setResponseCode(409).setHeader("Content-Type", "application/json")
                .setBody("{\"errorCode\":\"APP_NOT_ENABLED\"}"));

        assertThatThrownBy(() -> client.grant("org-a", BODY, "k"))
                .isInstanceOfSatisfying(WalletRejectedException.class,
                        e -> assertThat(e.errorCode()).isEqualTo("APP_NOT_ENABLED"));
    }

    @Test
    void aRefusalWithoutJsonHasNoCode() {
        server.enqueue(new MockResponse().setResponseCode(401).setBody("nope"));

        assertThatThrownBy(() -> client.grant("org-a", BODY, "k"))
                .isInstanceOfSatisfying(WalletRejectedException.class, e -> assertThat(e.errorCode()).isNull());
    }

    @Test
    void anOutageIsNotARefusal() {
        server.enqueue(new MockResponse().setResponseCode(503));

        assertThatThrownBy(() -> client.grant("org-a", BODY, "k")).isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void balanceIsSpendablePlusHeldAndAsksTheWalletUserEndpoint() throws InterruptedException {
        server.enqueue(new MockResponse().setHeader("Content-Type", "application/json")
                .setBody("{\"success\":true,\"responseObject\":{\"userId\":\"c1\",\"balance\":\"12.50\",\"held\":\"3.00\"}}"));

        assertThat(client.getBalance("c1")).isEqualByComparingTo("15.50");
        assertThat(server.takeRequest().getPath()).isEqualTo("/users/c1/balance");
    }

    @Test
    void theGrantSendsTheAmountAsAMoneyObject() throws InterruptedException {
        server.enqueue(new MockResponse().setResponseCode(200));

        client.grant("org-a", BODY, "k");

        assertThat(server.takeRequest().getBody().readUtf8()).contains("\"amount\":{\"code\":\"INR\",\"value\":1000.00}");
    }

    @Test
    void balanceIsReadFromMoneyObjects() {
        server.enqueue(new MockResponse().setHeader("Content-Type", "application/json")
                .setBody("{\"success\":true,\"responseObject\":{\"balance\":{\"code\":\"INR\",\"value\":12.5},"
                        + "\"held\":{\"code\":\"INR\",\"value\":3}}}"));

        assertThat(client.getBalance("c1")).isEqualByComparingTo("15.50");
    }

    @Test
    void aWalletWithNoAccountFieldsCountsAsZero() {
        server.enqueue(new MockResponse().setHeader("Content-Type", "application/json")
                .setBody("{\"success\":true,\"responseObject\":{}}"));

        assertThat(client.getBalance("c1")).isEqualByComparingTo("0");
    }

    @Test
    void anEmptyBalanceAnswerIsRefusedNotTreatedAsZero() {
        server.enqueue(new MockResponse().setHeader("Content-Type", "application/json")
                .setBody("{\"success\":true,\"responseObject\":null}"));

        assertThatThrownBy(() -> client.getBalance("c1")).isInstanceOf(WalletRejectedException.class);
    }

    @Test
    void aBalanceRefusalCarriesTheWalletsErrorCode() {
        server.enqueue(new MockResponse().setResponseCode(403).setHeader("Content-Type", "application/json")
                .setBody("{\"errorCode\":\"FORBIDDEN\"}"));

        assertThatThrownBy(() -> client.getBalance("c1")).isInstanceOfSatisfying(WalletRejectedException.class,
                e -> assertThat(e.errorCode()).isEqualTo("FORBIDDEN"));
    }

    @Test
    void aBalanceOutageIsDownstreamUnavailable() {
        server.enqueue(new MockResponse().setResponseCode(503));

        assertThatThrownBy(() -> client.getBalance("c1")).isInstanceOf(DownstreamUnavailableException.class);
    }
}
