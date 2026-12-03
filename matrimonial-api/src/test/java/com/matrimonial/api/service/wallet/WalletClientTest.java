package com.matrimonial.api.service.wallet;


import com.matrimonial.api.util.Money;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matrimonial.api.config.WalletProperties;
import com.matrimonial.api.exception.WalletRequestRejectedException;
import com.matrimonial.api.exception.WalletUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** The wallet HTTP adapter against a mocked wallet: headers, body, error mapping and retry rules. */
class WalletClientTest {

    private static final String BASE = "http://wallet.test";
    private static final String JOURNAL = "{\"success\":true,\"responseObject\":{\"journalId\":\"j-1\","
            + "\"journalType\":\"CONSUME\",\"totalAmount\":\"10.00\",\"replayed\":false}}";

    private MockRestServiceServer server;
    private WalletClient client;

    @BeforeEach
    void setUp() {
        WalletProperties properties = new WalletProperties();
        properties.setBaseUrl(BASE);
        properties.setServiceToken("svc-token");
        properties.setRetryInitialBackoff(Duration.ZERO);
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE);
        server = MockRestServiceServer.bindTo(builder).build();
        client = new WalletClient(builder.build(), properties, new ObjectMapper());
    }

    @Test
    void consumeSendsTheServiceTokenIdempotencyKeyAndBodyAndReadsTheJournal() {
        server.expect(requestTo(BASE + WalletConstants.CONSUME_PATH))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Rider-Service-Token", "svc-token"))
                .andExpect(header("X-Rider-Service-Name", "matrimonial-api"))
                .andExpect(header("Idempotency-Key", "MATRIMONY:CONTACT_REVEAL:user-1:profile-9"))
                .andExpect(request -> assertThat(request.getHeaders().getFirst("X-Correlation-Id")).isNotBlank())
                .andExpect(jsonPath("$.userId").value("user-1"))
                .andExpect(jsonPath("$.appCode").value("PASUPU_KUMKUMA_MATRIMONY_APP"))
                .andExpect(jsonPath("$.amount.code").value("INR"))
                .andExpect(jsonPath("$.amount.value").value(10.00))
                .andExpect(jsonPath("$.referenceType").value("MATRIMONY_CONTACT_REVEAL"))
                .andExpect(jsonPath("$.referenceId").value("profile-9"))
                .andRespond(withSuccess(JOURNAL, MediaType.APPLICATION_JSON));

        WalletJournal journal = client.consume("user-1", Money.of(new BigDecimal("10.00"), "INR"), "MATRIMONY_CONTACT_REVEAL",
                "profile-9", null, "MATRIMONY:CONTACT_REVEAL:user-1:profile-9");

        assertThat(journal).isEqualTo(new WalletJournal("j-1", "CONSUME", Money.of(new BigDecimal("10.00"), "INR"), false));
        server.verify();
    }

    @Test
    void aBusinessRefusalIsNotRetriedAndKeepsTheWalletErrorCode() {
        server.expect(ExpectedCount.once(), requestTo(BASE + WalletConstants.CONSUME_PATH))
                .andRespond(withStatus(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"success\":false,\"errorCode\":\"INSUFFICIENT_BALANCE\",\"message\":\"Not enough credits\"}"));

        assertThatThrownBy(() -> client.consume("user-1", Money.of(BigDecimal.TEN, "INR"), "T", "r", null, "k"))
                .isInstanceOfSatisfying(WalletRequestRejectedException.class, e -> {
                    assertThat(e.getWalletErrorCode()).isEqualTo("INSUFFICIENT_BALANCE");
                    assertThat(e.getWalletStatus()).isEqualTo(409);
                });
        server.verify();
    }

    @Test
    void transientFailuresAreRetriedWithTheSameIdempotencyKey() {
        server.expect(ExpectedCount.times(2), requestTo(BASE + WalletConstants.CONSUME_PATH))
                .andExpect(header("Idempotency-Key", "k-1"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(ExpectedCount.once(), requestTo(BASE + WalletConstants.CONSUME_PATH))
                .andExpect(header("Idempotency-Key", "k-1"))
                .andRespond(withSuccess(JOURNAL, MediaType.APPLICATION_JSON));

        assertThat(client.consume("user-1", Money.of(BigDecimal.TEN, "INR"), "T", "r", null, "k-1").journalId()).isEqualTo("j-1");
        server.verify();
    }

    @Test
    void anOutageAfterAllAttemptsIs503NeverSuccess() {
        ResponseCreator timeout = request -> {
            throw new SocketTimeoutException("Read timed out");
        };
        server.expect(ExpectedCount.times(3), requestTo(BASE + WalletConstants.GRANTS_PATH)).andRespond(timeout);

        assertThatThrownBy(() -> client.grant("user-1", Money.of(BigDecimal.TEN, "INR"), "reason", "MATRIMONY_REFERRAL", "ref-1", "k"))
                .isInstanceOfSatisfying(WalletUnavailableException.class,
                        e -> assertThat(e.getHttpStatus().value()).isEqualTo(503));
        server.verify();
    }

    @Test
    void aServerErrorIsUnavailableWithoutARetry() {
        server.expect(ExpectedCount.once(), requestTo(BASE + WalletConstants.REFUNDS_PATH))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThatThrownBy(() -> client.refund("j-1", Money.of(BigDecimal.TEN, "INR"), "reason", "k"))
                .isInstanceOf(WalletUnavailableException.class);
        server.verify();
    }

    @Test
    void anActivationWithoutCommissionReturnsNullAndLinksCarryNoIdempotencyKey() {
        server.expect(requestTo(BASE + WalletConstants.AGENT_LINKS_PATH))
                .andExpect(jsonPath("$.source").value("MATRIMONY_REFERRAL"))
                .andExpect(jsonPath("$.customerUserId").value("cust-1"))
                .andExpect(jsonPath("$.agentUserId").value("agent-1"))
                .andExpect(request -> assertThat(request.getHeaders().containsKey("Idempotency-Key")).isFalse())
                .andRespond(withSuccess("{\"success\":true,\"responseObject\":{\"linkId\":\"l-1\"}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE + WalletConstants.AGENT_ACTIVATIONS_PATH))
                .andExpect(header("Idempotency-Key", "MATRIMONY:ACTIVATION:cust-1"))
                .andRespond(withSuccess("{\"success\":true,\"responseObject\":null}", MediaType.APPLICATION_JSON));

        client.linkAgent("cust-1", "agent-1", "MATRIMONY_REFERRAL");
        assertThat(client.reportActivation("cust-1", "cust-1", "MATRIMONY:ACTIVATION:cust-1")).isNull();
        server.verify();
    }
}
