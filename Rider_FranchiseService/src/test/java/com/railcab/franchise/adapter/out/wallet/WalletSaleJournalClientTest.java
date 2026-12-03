package com.railcab.franchise.adapter.out.wallet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.config.WalletProperties;
import com.railcab.franchise.domain.reconciliation.WalletSaleJournals;
import com.railcab.resilient.ResilientCaller;

/** Reading Wallet's sale lookup answer: both amount shapes, a share without a person, and an answer without a list. */
class WalletSaleJournalClientTest {

    private final WalletSaleJournalClient client = new WalletSaleJournalClient(WebClient.builder(), mock(WalletProperties.class),
            mock(ResilientCaller.class), new ObjectMapper(), "token");

    @Test
    void readsTheSalesInEitherAmountShape() {
        List<WalletSaleJournals.Sale> sales = client.sales("""
                {"success":true,"responseObject":[{"eventId":"e1","requestType":"RIDE_COMPLETED","status":"POSTED",
                  "gross":{"code":"INR","value":100.00},
                  "shares":[{"party":"PLATFORM","amount":10.00},{"party":"PROVIDER","userId":"d1","amount":"90.00"}]}]}""");

        assertThat(sales).singleElement().satisfies(sale -> {
            assertThat(sale.gross()).isEqualByComparingTo("100");
            assertThat(sale.shares()).extracting(WalletSaleJournals.Share::userId).containsExactly(null, "d1");
            assertThat(sale.shares().get(1).amount()).isEqualByComparingTo("90");
        });
    }

    @Test
    void anAnswerWithoutAListIsAnErrorNotAnEmptyDay() {
        assertThatThrownBy(() -> client.sales("{\"success\":false}")).isInstanceOf(IllegalStateException.class);
    }
}
