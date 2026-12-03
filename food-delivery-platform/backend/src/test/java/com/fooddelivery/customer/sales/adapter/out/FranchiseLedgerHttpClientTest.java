package com.fooddelivery.customer.sales.adapter.out;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fooddelivery.customer.sales.domain.PaymentSource;
import com.fooddelivery.customer.sales.domain.SalePosting;
import com.fooddelivery.customer.sales.domain.SalesLedger;
import com.fooddelivery.customer.sales.domain.SalesLedgerUnavailableException;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.match.MockRestRequestMatchers;
import org.springframework.web.client.RestClient;

class FranchiseLedgerHttpClientTest {

  private static final String URL = "http://franchise/api/v1/franchise/internal/ledger/postings";

  private MockRestServiceServer server;
  private FranchiseLedgerHttpClient client;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder().baseUrl("http://franchise");
    server = MockRestServiceServer.bindTo(builder).build();
    client = new FranchiseLedgerHttpClient(builder.build(), "svc-token");
  }

  private static SalePosting posting(PaymentSource source, String payer) {
    return new SalePosting(
        "default",
        "food-order-delivered:o1",
        "FOOD_ORDER_DELIVERED",
        "FOOD_DELIVER_APP",
        "INR",
        new BigDecimal("251.50"),
        LocalDate.of(2026, 11, 10),
        "owner-1",
        "HYDERABAD",
        "cust-1",
        source,
        payer);
  }

  private static String answer(String wallet) {
    return "{\"responseObject\":{\"duplicate\":false,\"entries\":4,\"wallet\":\"" + wallet + "\"}}";
  }

  @Test
  void sendsTheContractWithTokenAndIdempotencyKeyAndReadsSaleBooked() {
    server
        .expect(requestTo(URL))
        .andExpect(method(HttpMethod.POST))
        .andExpect(header("X-Rider-Service-Token", "svc-token"))
        .andExpect(header("Idempotency-Key", "food-order-delivered:o1"))
        .andExpect(header("X-Correlation-ID", "food-order-delivered:o1"))
        .andExpect(jsonPath("$.tenantId").value("default"))
        .andExpect(jsonPath("$.franchiseId").doesNotExist())
        .andExpect(jsonPath("$.eventId").value("food-order-delivered:o1"))
        .andExpect(jsonPath("$.eventType").value("FOOD_ORDER_DELIVERED"))
        .andExpect(jsonPath("$.vertical").value("FOOD_DELIVER_APP"))
        .andExpect(jsonPath("$.gross.code").value("INR"))
        .andExpect(jsonPath("$.gross.value").value(251.50))
        .andExpect(jsonPath("$.occurredOn").value("2026-11-10"))
        .andExpect(jsonPath("$.providerUserId").value("owner-1"))
        .andExpect(jsonPath("$.cityCode").value("HYDERABAD"))
        .andExpect(jsonPath("$.customerUserId").value("cust-1"))
        .andExpect(jsonPath("$.payment.source").value("GATEWAY"))
        .andExpect(jsonPath("$.payment.payerUserId").doesNotExist())
        .andRespond(withSuccess(answer("SALE_BOOKED"), MediaType.APPLICATION_JSON));

    SalesLedger.Result result = client.post(posting(PaymentSource.GATEWAY, null));

    assertThat(result.outcome()).isEqualTo(SalesLedger.Outcome.BOOKED);
    assertThat(result.status()).isEqualTo("SALE_BOOKED");
    server.verify();
  }

  @Test
  void walletPaymentCarriesThePayer() {
    server
        .expect(requestTo(URL))
        .andExpect(MockRestRequestMatchers.jsonPath("$.payment.source").value("WALLET"))
        .andExpect(jsonPath("$.payment.payerUserId").value("cust-1"))
        .andRespond(withSuccess(answer("SALE_BOOKED"), MediaType.APPLICATION_JSON));
    assertThat(client.post(posting(PaymentSource.WALLET, "cust-1")).outcome())
        .isEqualTo(SalesLedger.Outcome.BOOKED);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {"SALES_JOURNAL_DISABLED", "SALE_REVERSED", "ORGANIZATION_SALE", "CREDITED"})
  void anyOtherStatusIsNotBooked(String wallet) {
    server
        .expect(requestTo(URL))
        .andRespond(withSuccess(answer(wallet), MediaType.APPLICATION_JSON));
    SalesLedger.Result result = client.post(posting(PaymentSource.GATEWAY, null));
    assertThat(result.outcome()).isEqualTo(SalesLedger.Outcome.NOT_BOOKED);
    assertThat(result.status()).isEqualTo(wallet);
  }

  @Test
  void anEmptyAnswerIsNotBooked() {
    server.expect(requestTo(URL)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
    assertThat(client.post(posting(PaymentSource.GATEWAY, null)).outcome())
        .isEqualTo(SalesLedger.Outcome.NOT_BOOKED);
  }

  @Test
  void walletRefusalIsNotBookedAndRetried() {
    server
        .expect(requestTo(URL))
        .andRespond(
            withStatus(HttpStatus.CONFLICT)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"errorCode\":\"SALE_REFUSED\"}"));
    SalesLedger.Result result = client.post(posting(PaymentSource.GATEWAY, null));
    assertThat(result.outcome()).isEqualTo(SalesLedger.Outcome.NOT_BOOKED);
    assertThat(result.status()).isEqualTo("SALE_REFUSED");
  }

  @ParameterizedTest
  @ValueSource(ints = {400, 404, 409, 422})
  void answersAboutTheSaleAreRefusals(int status) {
    server
        .expect(requestTo(URL))
        .andRespond(withStatus(HttpStatus.valueOf(status)).body("{\"errorCode\":\"X\"}"));
    SalesLedger.Result result = client.post(posting(PaymentSource.GATEWAY, null));
    assertThat(result.outcome()).isEqualTo(SalesLedger.Outcome.REFUSED);
    assertThat(result.status()).isEqualTo("HTTP_" + status);
  }

  @ParameterizedTest
  @ValueSource(ints = {401, 403, 500, 503})
  void tokenProblemsAndServerErrorsAreAnOutage(int status) {
    server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.valueOf(status)));
    assertThatThrownBy(() -> client.post(posting(PaymentSource.GATEWAY, null)))
        .isInstanceOf(SalesLedgerUnavailableException.class)
        .hasMessageContaining(String.valueOf(status));
  }

  @Test
  void anUnreachableServiceIsAnOutage() {
    server
        .expect(requestTo(URL))
        .andRespond(
            request -> {
              throw new java.net.ConnectException("refused");
            });
    assertThatThrownBy(() -> client.post(posting(PaymentSource.GATEWAY, null)))
        .isInstanceOf(SalesLedgerUnavailableException.class);
  }
}
