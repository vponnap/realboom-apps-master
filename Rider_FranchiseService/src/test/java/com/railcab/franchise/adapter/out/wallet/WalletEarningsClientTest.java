package com.railcab.franchise.adapter.out.wallet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClient;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.config.ResilienceProperties;
import com.railcab.franchise.config.WalletProperties;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.earnings.EarningsOwnerType;
import com.railcab.franchise.domain.earnings.EarningsState;
import com.railcab.franchise.domain.earnings.WalletEarnings;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.ResilientCaller;

import reactor.core.publisher.Mono;

/** The wallet earnings client against a stubbed wallet: paths, headers, the pending/available split, refusals and an outage. */
class WalletEarningsClientTest {

    private final List<ClientRequest> requests = new ArrayList<>();
    private final List<String> bodies = new ArrayList<>();
    private Function<ClientRequest, ClientResponse> server = r -> json(HttpStatus.OK, "{\"success\":true,\"responseObject\":{}}");

    private static ClientResponse json(HttpStatus status, String body) {
        return ClientResponse.create(status).header("Content-Type", MediaType.APPLICATION_JSON_VALUE).body(body).build();
    }

    private WalletEarningsClient client() {
        ExchangeFunction exchange = request -> {
            requests.add(request);
            if (request.method().name().equals("GET")) {
                return Mono.just(server.apply(request));
            }
            var out = new org.springframework.mock.http.client.reactive.MockClientHttpRequest(request.method(), request.url());
            request.writeTo(out, org.springframework.web.reactive.function.client.ExchangeStrategies.withDefaults()).block();
            bodies.add(out.getBodyAsString().block());
            return Mono.just(server.apply(request));
        };
        ResilienceProperties resilience = new ResilienceProperties(2000, 2, 5, 20, 10, 50f, 1000);
        return new WalletEarningsClient(WebClient.builder().exchangeFunction(exchange),
                new WalletProperties(true, "http://wallet", "rider-franchise-service", resilience),
                new ResilientCaller("test-wallet", resilience.toProfile()), new ObjectMapper(), "svc-token");
    }

    private void answer(String responseObject) {
        server = r -> json(HttpStatus.OK, "{\"success\":true,\"responseObject\":" + responseObject + "}");
    }

    @Test
    void theBalanceComesFromTheWalletWithPendingApartFromAvailable() {
        answer("{\"ownerType\":\"FRANCHISE\",\"ownerId\":\"f1\",\"settled\":{\"code\":\"INR\",\"value\":300.00},\"pending\":{\"code\":\"INR\",\"value\":\"50.00\"},"
                + "\"reserved\":{\"code\":\"INR\",\"value\":60},\"available\":{\"code\":\"INR\",\"value\":240}}");

        WalletEarnings.Balance balance = client().balance("org-a", EarningsOwnerType.FRANCHISE, "f1");

        assertThat(balance.currency()).isEqualTo("INR");
        assertThat(balance.settled()).isEqualByComparingTo("300");
        assertThat(balance.pending()).isEqualByComparingTo("50");
        assertThat(balance.available()).isEqualByComparingTo("240");
        ClientRequest request = requests.get(0);
        assertThat(request.method().name()).isEqualTo("GET");
        assertThat(request.url().toString()).isEqualTo("http://wallet/api/v1/wallet/internal/earnings/FRANCHISE/f1/balance");
        assertThat(request.headers().getFirst("X-Rider-Service-Token")).isEqualTo("svc-token");
        assertThat(request.headers().getFirst("X-Tenant-Id")).isEqualTo("org-a");
    }

    @Test
    void entriesAskForThePendingTwinAndThePeriodAndArePaged() {
        answer("{\"content\":[{\"entryId\":\"le-1\",\"journalType\":\"SALE\",\"direction\":\"CREDIT\",\"amount\":{\"code\":\"INR\",\"value\":40},"
                + "\"postedAt\":\"2026-10-31T10:00:00Z\",\"journalStatus\":\"POSTED\"}],\"page\":0,\"size\":20,\"totalElements\":1}");

        Paging.Result<WalletEarnings.Entry> page = client().entries("org-a", EarningsOwnerType.AGENT, "agent-1", EarningsState.PENDING,
                LocalDate.parse("2026-10-01"), LocalDate.parse("2026-10-31"), new Paging.Query(0, 20));

        assertThat(page.totalElements()).isEqualTo(1);
        assertThat(page.items().get(0).amount()).isEqualByComparingTo("40");
        assertThat(page.items().get(0).currency()).isEqualTo("INR");
        assertThat(requests.get(0).url().toString()).isEqualTo(
                "http://wallet/api/v1/wallet/internal/earnings/AGENT/agent-1/entries?state=PENDING&page=0&size=20&from=2026-10-01&to=2026-10-31");
    }

    @Test
    void aPayoutIsAskedWithThePersonsTokenAndKeyAndNoServiceToken() {
        answer("{\"payoutId\":\"wp-1\",\"ownerType\":\"FRANCHISE\",\"ownerId\":\"f1\",\"appCode\":\"RIDE\",\"amount\":{\"code\":\"INR\",\"value\":200},"
                + "\"status\":\"PENDING_APPROVAL\",\"replayed\":false}");

        WalletEarnings.Payout payout = client().requestPayout("org-a", EarningsOwnerType.FRANCHISE, "f1", "Bearer user", "k-1",
                new WalletEarnings.PayoutAsk("RIDE", new BigDecimal("200.00"), "INR", "monthly"));

        assertThat(payout.payoutId()).isEqualTo("wp-1");
        assertThat(payout.ownerType()).isEqualTo(EarningsOwnerType.FRANCHISE);
        ClientRequest request = requests.get(0);
        assertThat(request.url().toString()).isEqualTo("http://wallet/api/v1/wallet/me/franchises/f1/payouts");
        assertThat(request.headers().getFirst("Authorization")).isEqualTo("Bearer user");
        assertThat(request.headers().getFirst("Idempotency-Key")).isEqualTo("k-1");
        assertThat(request.headers().getFirst("X-Rider-Service-Token")).isNull();
        assertThat(bodies.get(0)).contains("\"appCode\":\"RIDE\"").contains("\"code\":\"INR\"").contains("\"note\":\"monthly\"");

        client().requestPayout("org-a", EarningsOwnerType.AGENT, "agent-1", "Bearer user", "k-2",
                new WalletEarnings.PayoutAsk("RIDE", new BigDecimal("1"), "INR", null));
        assertThat(requests.get(1).url().toString()).isEqualTo("http://wallet/api/v1/wallet/me/payouts");
    }

    @Test
    void refusalsKeepTheirKind() {
        server = r -> json(HttpStatus.CONFLICT, "{\"success\":false,\"message\":\"above the available balance\",\"errorCode\":\"INSUFFICIENT_BALANCE\"}");
        assertThatThrownBy(() -> client().requestPayout("org-a", EarningsOwnerType.AGENT, "a", "Bearer x", "k",
                new WalletEarnings.PayoutAsk("RIDE", BigDecimal.ONE, "INR", null)))
                .isInstanceOf(FranchiseException.class).hasMessageContaining("INSUFFICIENT_BALANCE")
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.CONFLICT);

        server = r -> json(HttpStatus.FORBIDDEN, "{\"success\":false,\"message\":\"not yours\",\"errorCode\":\"FORBIDDEN\"}");
        assertThatThrownBy(() -> client().balance("org-a", EarningsOwnerType.AGENT, "a"))
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.FORBIDDEN);
    }

    @Test
    void theWalletBeingDownIsDownstreamUnavailableAfterRetriesNeverAZeroBalance() {
        server = r -> json(HttpStatus.SERVICE_UNAVAILABLE, "{}");

        assertThatThrownBy(() -> client().balance("org-a", EarningsOwnerType.AGENT, "a")).isInstanceOf(DownstreamUnavailableException.class);
        assertThat(requests).as("a GET is retried").hasSizeGreaterThan(1);
    }

    @Test
    void anAnswerWithoutABodyIsAFailureNotNothingEarned() {
        server = r -> json(HttpStatus.OK, "{\"success\":true}");

        assertThatThrownBy(() -> client().balance("org-a", EarningsOwnerType.AGENT, "a")).isInstanceOf(IllegalStateException.class);
    }
}
