package com.matrimonial.api.service.franchise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.matrimonial.api.config.FranchiseClientProperties;
import com.matrimonial.api.config.InternalServiceProperties;
import com.matrimonial.api.util.Money;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

/** A posting sent with a payment counts as booked only when the franchise service answers SALE_BOOKED. */
class FranchiseLedgerClientTest {

    private static final FranchiseLedgerClient.Posting PAID = new FranchiseLedgerClient.Posting("org-a", null, "MATRIMONY:SALE:t1",
            "MATRIMONY_SUBSCRIPTION", "MATRIMONY", Money.of(new BigDecimal("999.00"), "INR"), LocalDate.of(2026, 11, 9), null,
            new FranchiseLedgerClient.Payment("GATEWAY", null));
    private static final FranchiseLedgerClient.Posting UNPAID = new FranchiseLedgerClient.Posting("org-a", "f1", "MATRIMONY_ACTIVATION:u1",
            "MATRIMONY_ACTIVATION", "MATRIMONY_ACTIVATION", Money.of(new BigDecimal("500.00"), "INR"), LocalDate.of(2026, 11, 9), "agent-1", null);

    private HttpServer server;
    private final AtomicReference<String> answer = new AtomicReference<>();
    private FranchiseLedgerClient client;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(FranchiseMatrimonyConstants.LEDGER_POSTINGS_PATH, exchange -> {
            byte[] body = answer.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
        FranchiseClientProperties properties = new FranchiseClientProperties();
        properties.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
        InternalServiceProperties internal = new InternalServiceProperties();
        internal.setServiceToken("token-1");
        client = new FranchiseLedgerClient(properties, internal, WebClient.builder());
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private void answers(String wallet) {
        String field = wallet == null ? "" : ",\"wallet\":\"" + wallet + "\"";
        answer.set("{\"success\":true,\"responseObject\":{\"duplicate\":false,\"entries\":3" + field + "}}");
    }

    @Test
    void aPaidSaleIsBookedOnSaleBooked() {
        answers("SALE_BOOKED");
        FranchiseLedgerClient.PostingResult result = client.post(PAID);
        assertThat(result.wallet()).isEqualTo("SALE_BOOKED");
        assertThat(result.entries()).isEqualTo(3);
    }

    @Test
    void aPaidSaleWithAnyOtherAnswerIsNotBooked() {
        for (String status : new String[] {"SALES_JOURNAL_DISABLED", "SALE_REVERSED", "ORGANIZATION_SALE", "CREDITED", "UNKNOWN", null}) {
            answers(status);
            assertThatThrownBy(() -> client.post(PAID)).isInstanceOf(SaleNotBookedException.class)
                    .satisfies(e -> assertThat(((SaleNotBookedException) e).walletStatus()).isEqualTo(status));
        }
    }

    @Test
    void aPostingWithoutPaymentKeepsTheLedgerAnswerAsBefore() {
        answers("CREDITED");
        assertThat(client.post(UNPAID).wallet()).isEqualTo("CREDITED");
        answers(null);
        assertThat(client.post(UNPAID).duplicate()).isFalse();
    }

    @Test
    void theTwoArgumentResultHasNoWalletStatus() {
        assertThat(new FranchiseLedgerClient.PostingResult(true, 2).wallet()).isNull();
        assertThatThrownBy(() -> FranchiseLedgerClient.requireBooked(PAID, new FranchiseLedgerClient.PostingResult(true, 2)))
                .isInstanceOf(SaleNotBookedException.class).hasMessageContaining("MATRIMONY:SALE:t1");
    }
}
