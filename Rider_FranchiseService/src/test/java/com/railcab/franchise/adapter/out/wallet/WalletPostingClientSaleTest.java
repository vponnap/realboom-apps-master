package com.railcab.franchise.adapter.out.wallet;


import com.railcab.franchise.common.money.Money;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.config.ResilienceProperties;
import com.railcab.franchise.config.WalletProperties;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.SaleRefusedException;
import com.railcab.franchise.domain.commission.WalletPosting;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;

import reactor.core.publisher.Mono;

/** A sale on the wire: path, organization, key and body; a refusal the payer cannot fix is a SaleRefusedException. */
class WalletPostingClientSaleTest {

    private static final WalletPosting.Sale SALE = new WalletPosting.Sale("BESTRIDE", "RIDE_COMPLETED", "ride-completed:r1",
            new BigDecimal("100"), WalletPosting.SaleSource.WALLET, "rider-1", List.of(
            new WalletPosting.SaleShare(CommissionParty.PLATFORM, null, new BigDecimal("15")),
            new WalletPosting.SaleShare(CommissionParty.PROVIDER, "drv-1", new BigDecimal("85"))));

    private final List<ClientRequest> sent = new ArrayList<>();

    private WalletPostingClient client(HttpStatus status, String body) {
        WebClient.Builder builder = WebClient.builder().exchangeFunction(request -> {
            sent.add(request);
            return Mono.just(ClientResponse.create(status).header("Content-Type", "application/json").body(body).build());
        });
        WalletProperties properties = new WalletProperties(true, "http://wallet", "rider-franchise-service",
                new ResilienceProperties(2000, 1, 10, 20, 10, 50, 30000));
        return new WalletPostingClient(builder, properties, new ResilientCaller("wallet-test", ResilienceProfile.defaults().withMaxAttempts(1)),
                new ObjectMapper(), "svc-token");
    }

    @Test
    void theSaleGoesToTheSalesPathKeyedByItsEventIdInTheOrganization() {
        client(HttpStatus.OK, "{\"success\":true}").bookSale("org-a", SALE);

        ClientRequest request = sent.get(0);
        assertThat(request.url().getPath()).isEqualTo("/api/v1/wallet/internal/sales");
        assertThat(request.headers().getFirst("X-Tenant-Id")).isEqualTo("org-a");
        assertThat(request.headers().getFirst("Idempotency-Key")).isEqualTo("sale:ride-completed:r1");
        assertThat(request.headers().getFirst("X-Rider-Service-Token")).isEqualTo("svc-token");
    }

    @Test
    void aDirectCollectionsChannelIsInTheBody_andLeftOutWhenThereIsNone() {
        WalletPosting.Sale cashByUpi = new WalletPosting.Sale("BESTRIDE", "RIDE_COMPLETED", "ride-completed:r2", new BigDecimal("100"),
                WalletPosting.SaleSource.CASH, null, SALE.shares(), "INR", "UPI");

        assertThat(WalletPostingClient.saleBody(cashByUpi)).containsEntry("channel", "UPI").containsEntry("source", "CASH")
                .doesNotContainKey("payerUserId");
        assertThat(WalletPostingClient.saleBody(SALE)).doesNotContainKey("channel");
    }

    @Test
    void theBodyHasEveryShareAsANumberWithTwoDecimalsAndLeavesOutUnknownPeople() {
        Map<String, Object> body = WalletPostingClient.saleBody(SALE);

        assertThat(body).containsEntry("appCode", "BESTRIDE").containsEntry("requestType", "RIDE_COMPLETED")
                .containsEntry("gross", new Money("INR", new BigDecimal("100.00"))).containsEntry("source", "WALLET").containsEntry("payerUserId", "rider-1");
        @SuppressWarnings("unchecked") List<Map<String, Object>> shares = (List<Map<String, Object>>) body.get("shares");
        assertThat(shares.get(0)).containsOnlyKeys("party", "amount").containsEntry("amount", new Money("INR", new BigDecimal("15.00")));
        assertThat(shares.get(1)).containsEntry("userId", "drv-1").containsEntry("party", "PROVIDER");
        assertThat(body).containsEntry("eventType", "RIDE_COMPLETED");
    }

    @Test
    void aV2ShareCarriesItsPartyTypeAndPartyIdAndAnUnknownPartyHasNoId() {
        Map<String, Object> owner = WalletPostingClient.saleShareBody(new WalletPosting.SaleShare(CommissionParty.OWNER, "f1",
                new BigDecimal("30"), WalletPosting.PartyType.FRANCHISE), "INR");
        Map<String, Object> agent = WalletPostingClient.saleShareBody(new WalletPosting.SaleShare(CommissionParty.AGENT, null,
                new BigDecimal("10"), WalletPosting.PartyType.AGENT), "INR");

        assertThat(owner).containsEntry("party", "OWNER").containsEntry("partyType", "FRANCHISE").containsEntry("partyId", "f1")
                .doesNotContainKey("userId");
        assertThat(agent).containsOnlyKeys("party", "partyType", "amount").containsEntry("partyType", "AGENT");
    }

    @Test
    void aPayerWhoCannotPayIsARefusalAndAnyOtherConflictStaysOne() {
        assertThatThrownBy(() -> client(HttpStatus.CONFLICT, "{\"success\":false,\"errorCode\":\"INSUFFICIENT_BALANCE\"}").bookSale("org-a", SALE))
                .isInstanceOfSatisfying(SaleRefusedException.class, e -> assertThat(e.walletErrorCode()).isEqualTo("INSUFFICIENT_BALANCE"));
        assertThatThrownBy(() -> client(HttpStatus.CONFLICT, "{\"success\":false,\"errorCode\":\"IDEMPOTENCY_CONFLICT\"}").bookSale("org-a", SALE))
                .isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> client(HttpStatus.CONFLICT, "not json").bookSale("org-a", SALE))
                .isInstanceOf(FranchiseException.class);
    }
}
