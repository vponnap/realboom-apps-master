package com.rider.rideservice.client;


import com.rider.rideservice.shared.Money;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.ResilientCaller;
import com.rider.rideservice.client.dto.SaleLedgerDtos.PostingRequest;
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

/** The ledger posting on the wire: path, plain body and token; an answer about the sale is a refusal, anything else an outage. */
class SaleLedgerClientTest {

    private static final PostingRequest SALE = PostingRequest.of("org-a", null, "ride-completed:r1", "RIDE_COMPLETED",
            "BESTRIDE_RIDER_APP", new Money("INR", new BigDecimal("100.00")), LocalDate.parse("2026-11-07"), "drv-1", "HYD");

    private MockWebServer server;
    private SaleLedgerClient client;

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        DownstreamResilienceProperties limits = new DownstreamResilienceProperties();
        limits.getFranchise().setMaxAttempts(1);
        ExchangeFilterFunction none = (request, next) -> next.exchange(request);
        client = new SaleLedgerClient(new OperatorClientConfig().franchiseServiceWebClient(HttpClient.create(), none,
                server.url("/").toString(), "token-1"), new ResilientCaller("franchise-service", limits.getFranchise().toProfile()));
    }

    @AfterEach
    void tearDown() throws IOException {
        server.shutdown();
    }

    @Test
    void postsTheSaleWithTheServiceToken() throws InterruptedException {
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"success\":true,\"responseObject\":{\"duplicate\":false,\"entries\":2}}"));

        assertThat(client.post(SALE)).isEqualTo(SaleLedgerClient.Outcome.BOOKED);

        RecordedRequest sent = server.takeRequest();
        assertThat(sent.getPath()).isEqualTo("/api/v1/franchise/internal/ledger/postings");
        assertThat(sent.getHeader("X-Rider-Service-Token")).isEqualTo("token-1");
        assertThat(sent.getBody().readUtf8()).doesNotContain("requestObject").contains("\"eventId\":\"ride-completed:r1\"")
                .contains("\"occurredOn\":\"2026-11-07\"").contains("\"providerUserId\":\"drv-1\"")
                .contains("\"gross\":{\"code\":\"INR\",\"value\":100.00}").doesNotContain("\"currency\"");
    }

    @Test
    void theRiderGoesOnTheWireAsTheCustomer() throws InterruptedException {
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"success\":true,\"responseObject\":{\"duplicate\":false,\"entries\":2}}"));

        client.post(PostingRequest.of("org-a", "f-9", "ride-completed:r2", "RIDE_COMPLETED", "BESTRIDE_RIDER_APP",
                new Money("INR", new BigDecimal("100.00")), LocalDate.parse("2026-11-07"), "drv-1", "HYD", null, "rider-7"));

        assertThat(server.takeRequest().getBody().readUtf8()).contains("\"customerUserId\":\"rider-7\"");
    }

    @Test
    void noPlanOrARefusedSaleIsARefusal() {
        server.enqueue(new MockResponse().setResponseCode(404));
        assertThat(client.post(SALE)).isEqualTo(SaleLedgerClient.Outcome.REFUSED);
        server.enqueue(new MockResponse().setResponseCode(400));
        assertThat(client.post(SALE)).isEqualTo(SaleLedgerClient.Outcome.REFUSED);
    }

    @Test
    void aTokenProblemOrAServerErrorIsUnavailable() {
        server.enqueue(new MockResponse().setResponseCode(401));
        assertThatThrownBy(() -> client.post(SALE)).isInstanceOf(DownstreamUnavailableException.class);
        server.enqueue(new MockResponse().setResponseCode(500));
        assertThatThrownBy(() -> client.post(SALE)).isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void aSaleTheWalletRefusedOrReversedIsASaleRefusal() {
        server.enqueue(new MockResponse().setResponseCode(409).setHeader("Content-Type", "application/json")
                .setBody("{\"success\":false,\"errorCode\":\"SALE_REFUSED\"}"));
        assertThat(client.post(SALE)).isEqualTo(SaleLedgerClient.Outcome.SALE_REFUSED);
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"success\":true,\"responseObject\":{\"wallet\":\"SALE_REVERSED\"}}"));
        assertThat(client.post(SALE)).isEqualTo(SaleLedgerClient.Outcome.SALE_REFUSED);
    }

    private static final PostingRequest PAID_SALE = PostingRequest.of("org-a", null, "ride-completed:r1", "RIDE_COMPLETED",
            "BESTRIDE_RIDER_APP", new Money("INR", new BigDecimal("100.00")), LocalDate.parse("2026-11-07"), "drv-1", "HYD",
            new com.rider.rideservice.client.dto.SaleLedgerDtos.Payment("WALLET", "rider-1"), "rider-1");

    private SaleLedgerClient.Outcome answer(PostingRequest request, String wallet) {
        String field = wallet == null ? "" : ",\"wallet\":\"" + wallet + "\"";
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"success\":true,\"responseObject\":{\"duplicate\":false,\"entries\":2" + field + "}}"));
        return client.post(request);
    }

    @Test
    void aPaidSaleIsBookedOnlyWhenTheJournalSaysSaleBooked() {
        assertThat(answer(PAID_SALE, "SALE_BOOKED")).isEqualTo(SaleLedgerClient.Outcome.BOOKED);
        assertThat(answer(PAID_SALE, "SALE_REVERSED")).isEqualTo(SaleLedgerClient.Outcome.SALE_REFUSED);
        assertThat(answer(PAID_SALE, OperatorClientConstants.SALES_JOURNAL_DISABLED)).isEqualTo(SaleLedgerClient.Outcome.NOT_BOOKED);
        assertThat(answer(PAID_SALE, "ORGANIZATION_SALE")).isEqualTo(SaleLedgerClient.Outcome.NOT_BOOKED);
        assertThat(answer(PAID_SALE, "CREDITED")).isEqualTo(SaleLedgerClient.Outcome.NOT_BOOKED);
        assertThat(answer(PAID_SALE, "SOMETHING_NEW")).isEqualTo(SaleLedgerClient.Outcome.NOT_BOOKED);
        assertThat(answer(PAID_SALE, null)).isEqualTo(SaleLedgerClient.Outcome.NOT_BOOKED);
    }

    @Test
    void anEmptyAnswerToAPaidSaleIsNotBooked() {
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody("{}"));
        assertThat(client.post(PAID_SALE)).isEqualTo(SaleLedgerClient.Outcome.NOT_BOOKED);
    }

    @Test
    void withoutAPaymentTheLegacyLedgerBookingCountsAsBooked() {
        assertThat(answer(SALE, "ORGANIZATION_SALE")).isEqualTo(SaleLedgerClient.Outcome.BOOKED);
        assertThat(answer(SALE, "CREDITED")).isEqualTo(SaleLedgerClient.Outcome.BOOKED);
        assertThat(answer(SALE, "DISABLED")).isEqualTo(SaleLedgerClient.Outcome.BOOKED);
        assertThat(answer(SALE, "SALE_BOOKED")).isEqualTo(SaleLedgerClient.Outcome.BOOKED);
        assertThat(answer(SALE, "SALE_REVERSED")).isEqualTo(SaleLedgerClient.Outcome.SALE_REFUSED);
    }
}
