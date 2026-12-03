package com.rider.rideservice.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.ResilientCaller;
import com.rider.rideservice.client.dto.DirectCollectionRequest;
import com.rider.rideservice.config.DownstreamResilienceProperties;
import com.rider.rideservice.config.PaymentClientConfig;
import com.rider.rideservice.shared.Money;
import java.io.IOException;
import java.math.BigDecimal;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import reactor.netty.http.client.HttpClient;

/** The direct-collection record on the wire: path, body, token and organization; an answer about it is a refusal, else an outage. */
class PaymentServiceClientTest {

    private static final DirectCollectionRequest COLLECTION = new DirectCollectionRequest("r1", "c1", "drv-1",
            new Money("INR", new BigDecimal("120.00")), "UPI");

    private MockWebServer server;
    private PaymentServiceClient client;

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        DownstreamResilienceProperties limits = new DownstreamResilienceProperties();
        limits.getPayment().setMaxAttempts(1);
        ExchangeFilterFunction none = (request, next) -> next.exchange(request);
        PaymentClientConfig config = new PaymentClientConfig();
        client = new PaymentServiceClient(config.paymentServiceWebClient(HttpClient.create(), none, server.url("/").toString(),
                "token-1"), config.paymentResilientCaller(limits));
    }

    @AfterEach
    void tearDown() throws IOException {
        server.shutdown();
    }

    @Test
    void postsTheCollectionWithTheServiceTokenAndTheRidesOrganization() throws InterruptedException {
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody("{}"));

        assertThat(client.recordDirectCollection("org-a", COLLECTION)).isEqualTo(PaymentServiceClient.Outcome.RECORDED);

        RecordedRequest sent = server.takeRequest();
        assertThat(sent.getMethod()).isEqualTo("POST");
        assertThat(sent.getPath()).isEqualTo("/api/v1/internal/payments/direct-collections");
        assertThat(sent.getHeader("X-Rider-Service-Token")).isEqualTo("token-1");
        assertThat(sent.getHeader("X-Tenant-Id")).isEqualTo("org-a");
        assertThat(sent.getBody().readUtf8()).contains("\"rideId\":\"r1\"").contains("\"channel\":\"UPI\"")
                .contains("\"driverId\":\"drv-1\"").contains("\"amount\":{\"code\":\"INR\",\"value\":120.00}");
    }

    @Test
    void aRideWithoutOrganizationSendsNoTenantHeader() throws InterruptedException {
        server.enqueue(new MockResponse().setResponseCode(201));

        assertThat(client.recordDirectCollection(null, COLLECTION)).isEqualTo(PaymentServiceClient.Outcome.RECORDED);
        assertThat(server.takeRequest().getHeader("X-Tenant-Id")).isNull();
    }

    @Test
    void anAnswerAboutTheRecordIsARefusal() {
        for (int status : new int[] {400, 404, 409, 422}) {
            server.enqueue(new MockResponse().setResponseCode(status));
            assertThat(client.recordDirectCollection("org-a", COLLECTION)).isEqualTo(PaymentServiceClient.Outcome.REFUSED);
        }
    }

    @Test
    void aTokenProblemOrAServerErrorIsAnOutage() {
        server.enqueue(new MockResponse().setResponseCode(401));
        assertThatThrownBy(() -> client.recordDirectCollection("org-a", COLLECTION))
                .isInstanceOf(DownstreamUnavailableException.class);
        server.enqueue(new MockResponse().setResponseCode(503));
        assertThatThrownBy(() -> client.recordDirectCollection("org-a", COLLECTION))
                .isInstanceOf(DownstreamUnavailableException.class);
    }
}
