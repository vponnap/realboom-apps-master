package com.rider.driverearningsservice.client;


import com.rider.driverearningsservice.shared.money.Money;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import com.rider.driverearningsservice.shared.exception.DriverEarningsServiceException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The Wallet's payable amount and payouts on the wire: path, key, body; a payout over the earnings is the driver's own error. */
class WalletEarningsClientTest {

    private final List<ClientRequest> sent = new ArrayList<>();

    private WalletEarningsClient client(HttpStatus status, String body) {
        WebClient webClient = WebClient.builder().baseUrl("http://wallet/api/v1/wallet/internal").exchangeFunction(request -> {
            sent.add(request);
            return Mono.just(ClientResponse.create(status).header("Content-Type", "application/json").body(body).build());
        }).build();
        return new WalletEarningsClient(webClient, new ResilientCaller("wallet-test",
                ResilienceProfile.defaults().withCallTimeout(Duration.ofSeconds(2)).withMaxAttempts(1)));
    }

    @Test
    void payableIsReadFromTheDriversWalletEarnings() {
        BigDecimal payable = client(HttpStatus.OK, "{\"success\":true,\"responseObject\":{\"earnings\":173.00,\"dues\":0.00,\"payable\":173.00}}")
                .payable("drv-1");

        assertThat(payable).isEqualByComparingTo("173.00");
        assertThat(sent.get(0).url().getPath()).isEqualTo("/api/v1/wallet/internal/drivers/drv-1/earnings");
    }

    @Test
    void payableIsReadFromTheMoneyObjectToo() {
        BigDecimal payable = client(HttpStatus.OK,
                "{\"success\":true,\"responseObject\":{\"payable\":{\"code\":\"INR\",\"value\":88.5}}}").payable("drv-1");

        assertThat(payable).isEqualByComparingTo("88.50").hasScaleOf(2);
        assertThatThrownBy(() -> client(HttpStatus.OK, "{\"success\":true,\"responseObject\":{\"payable\":{\"code\":\"INR\"}}}")
                .payable("drv-1")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aPayoutIsKeyedByItsIdAndAReturnByItsOwnKey() {
        WalletEarningsClient wallet = client(HttpStatus.OK, "{\"success\":true}");

        wallet.bookPayout("drv-1", "BESTRIDE_RIDER_APP", "po-1", Money.of(new BigDecimal("50"), "INR"));
        wallet.returnPayout("drv-1", "BESTRIDE_RIDER_APP", "po-1", Money.of(new BigDecimal("50"), "INR"));

        assertThat(sent.get(0).url().getPath()).isEqualTo("/api/v1/wallet/internal/drivers/payouts");
        assertThat(sent.get(0).headers().getFirst("Idempotency-Key")).isEqualTo("driver-payout:po-1");
        assertThat(sent.get(1).url().getPath()).isEqualTo("/api/v1/wallet/internal/drivers/payout-returns");
        assertThat(sent.get(1).headers().getFirst("Idempotency-Key")).isEqualTo("driver-payout-return:po-1");
    }

    @Test
    void aPayoutOverTheEarningsIsRefusedAndAnyOtherErrorIsNotHidden() {
        assertThatThrownBy(() -> client(HttpStatus.CONFLICT, "{\"success\":false,\"errorCode\":\"INSUFFICIENT_BALANCE\"}")
                .bookPayout("drv-1", "APP", "po-2", Money.of(BigDecimal.TEN, "INR"))).isInstanceOf(DriverEarningsServiceException.class);
        assertThatThrownBy(() -> client(HttpStatus.BAD_REQUEST, "{\"success\":false,\"errorCode\":\"VALIDATION_ERROR\"}")
                .bookPayout("drv-1", "APP", "po-3", Money.of(BigDecimal.TEN, "INR"))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> client(HttpStatus.OK, "{\"success\":true,\"responseObject\":{}}").payable("drv-1"))
                .isInstanceOf(IllegalStateException.class);
    }
}
