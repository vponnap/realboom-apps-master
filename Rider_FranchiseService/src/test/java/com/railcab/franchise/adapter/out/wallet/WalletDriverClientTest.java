package com.railcab.franchise.adapter.out.wallet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.config.ResilienceProperties;
import com.railcab.franchise.config.WalletProperties;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.subscription.DriverWallet;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;

import reactor.core.publisher.Mono;

/** The driver's balance and the cashback on the wire: paths, organization, key and body; answers and refusals read right. */
class WalletDriverClientTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final List<ClientRequest> sent = new ArrayList<>();
    private final List<String> bodies = new ArrayList<>();

    private WalletDriverClient client(HttpStatus status, String body) {
        WebClient.Builder builder = WebClient.builder().exchangeFunction(request -> {
            sent.add(request);
            var out = new org.springframework.mock.http.client.reactive.MockClientHttpRequest(request.method(), request.url());
            request.writeTo(out, ExchangeStrategies.withDefaults()).block();
            bodies.add(out.getBodyAsString().defaultIfEmpty("").block());
            return Mono.just(ClientResponse.create(status).header("Content-Type", "application/json").body(body).build());
        });
        WalletProperties properties = new WalletProperties(true, "http://wallet", "rider-franchise-service",
                new ResilienceProperties(2000, 1, 10, 20, 10, 50, 30000));
        return new WalletDriverClient(builder, properties, new ResilientCaller("wallet-test", ResilienceProfile.defaults().withMaxAttempts(1)),
                mapper, "svc-token");
    }

    @Test
    void theBalanceIsReadForTheDriverInTheOrganization() {
        DriverWallet.Balance balance = client(HttpStatus.OK, "{\"success\":true,\"responseObject\":{\"driverUserId\":\"drv-1\","
                + "\"earnings\":{\"code\":\"INR\",\"value\":40.50},\"dues\":{\"code\":\"INR\",\"value\":12}}}").balance("org-a", "drv-1");

        assertThat(balance.earnings()).isEqualByComparingTo("40.50");
        assertThat(balance.dues()).isEqualByComparingTo("12");
        ClientRequest request = sent.get(0);
        assertThat(request.url().getPath()).isEqualTo("/api/v1/wallet/internal/drivers/drv-1/earnings");
        assertThat(request.headers().getFirst("X-Tenant-Id")).isEqualTo("org-a");
        assertThat(request.headers().getFirst("X-Rider-Service-Token")).isEqualTo("svc-token");
    }

    @Test
    void anAnswerWithoutABodyIsAnErrorNotAZeroBalance() {
        assertThatThrownBy(() -> client(HttpStatus.OK, "{\"success\":true}").balance("org-a", "drv-1"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> client(HttpStatus.OK, "not json").balance("org-a", "drv-1"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void theCashbackIsKeyedByItsEventIdAndNamesTheReference() throws Exception {
        client(HttpStatus.OK, "{\"success\":true}").creditCashback("org-a", "BESTRIDE_RIDER_APP", "drv-1", new BigDecimal("50.00"), "INR",
                "driver-subscription-cashback:s1:2026-10-31");

        ClientRequest request = sent.get(0);
        assertThat(request.url().getPath()).isEqualTo("/api/v1/wallet/internal/drivers/promotion-credits");
        assertThat(request.headers().getFirst("Idempotency-Key")).isEqualTo("promotion-credit:driver-subscription-cashback:s1:2026-10-31");
        assertThat(request.headers().getFirst("X-Tenant-Id")).isEqualTo("org-a");
        JsonNode body = mapper.readTree(bodies.get(0));
        assertThat(body.path("driverUserId").asText()).isEqualTo("drv-1");
        assertThat(body.path("appCode").asText()).isEqualTo("BESTRIDE_RIDER_APP");
        assertThat(body.path("reference").asText()).isEqualTo("DRIVER_SUBSCRIPTION_CASHBACK");
        assertThat(body.path("eventId").asText()).isEqualTo("driver-subscription-cashback:s1:2026-10-31");
        assertThat(body.path("amount").path("code").asText()).isEqualTo("INR");
        assertThat(body.path("amount").path("value").decimalValue()).isEqualByComparingTo("50.00");
    }

    @Test
    void refusalsAreTheWalletsAnswerAndAnOutageIsUnavailable() {
        assertThatThrownBy(() -> client(HttpStatus.CONFLICT, "{}").creditCashback("org-a", "APP", "d", BigDecimal.ONE, "INR", "e"))
                .isInstanceOfSatisfying(FranchiseException.class, e -> assertThat(e.kind()).isEqualTo(FranchiseException.Kind.CONFLICT));
        assertThatThrownBy(() -> client(HttpStatus.NOT_FOUND, "{}").balance("org-a", "d"))
                .isInstanceOfSatisfying(FranchiseException.class, e -> assertThat(e.kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND));
        assertThatThrownBy(() -> client(HttpStatus.BAD_REQUEST, "{}").balance("org-a", "d"))
                .isInstanceOfSatisfying(FranchiseException.class, e -> assertThat(e.kind()).isEqualTo(FranchiseException.Kind.INVALID));
        assertThatThrownBy(() -> client(HttpStatus.SERVICE_UNAVAILABLE, "{}").balance("org-a", "d"))
                .isInstanceOfAny(DownstreamUnavailableException.class, IllegalStateException.class);
    }
}
