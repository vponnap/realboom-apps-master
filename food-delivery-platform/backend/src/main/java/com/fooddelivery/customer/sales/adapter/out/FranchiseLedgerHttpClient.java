package com.fooddelivery.customer.sales.adapter.out;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.fooddelivery.customer.sales.domain.SalePosting;
import com.fooddelivery.customer.sales.domain.SalesLedger;
import com.fooddelivery.customer.sales.domain.SalesLedgerUnavailableException;
import java.math.BigDecimal;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Posts a food sale to Rider_FranchiseService ({@code POST
 * /api/v1/franchise/internal/ledger/postings}) with the shared service token. The ledger stores an
 * event id once, so a repeat is harmless. This product is outside the Rider composite build, so it
 * does not use {@code Rider_ResilientClient}: the call has explicit timeouts (the RestClient is
 * built with them), is not retried inline, and every retry is the outbox's own backoff.
 */
public class FranchiseLedgerHttpClient implements SalesLedger {

  private final RestClient franchise;
  private final String serviceToken;

  public FranchiseLedgerHttpClient(RestClient franchise, String serviceToken) {
    this.franchise = franchise;
    this.serviceToken = serviceToken;
  }

  /** The money shape of the contract: {@code {code, value}}. */
  record Money(String code, BigDecimal value) {}

  /** How the sale was paid. */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  record Payment(String source, String payerUserId) {}

  /** The posting request body; null fields are left out. */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  record PostingRequest(
      String tenantId,
      String franchiseId,
      String eventId,
      String eventType,
      String vertical,
      Money gross,
      String occurredOn,
      String providerUserId,
      String cityCode,
      String customerUserId,
      Payment payment) {}

  static PostingRequest requestOf(SalePosting p) {
    return new PostingRequest(
        p.tenantId(),
        null,
        p.eventId(),
        p.eventType(),
        p.vertical(),
        new Money(p.currency(), p.gross()),
        p.occurredOn().toString(),
        p.providerUserId(),
        p.cityCode(),
        p.customerUserId(),
        new Payment(p.paymentSource().name(), p.payerUserId()));
  }

  @Override
  public Result post(SalePosting posting) {
    try {
      JsonNode answer =
          franchise
              .post()
              .uri(FranchiseLedgerConstants.POSTINGS_PATH)
              .contentType(MediaType.APPLICATION_JSON)
              .header(FranchiseLedgerConstants.SERVICE_TOKEN_HEADER, serviceToken)
              .header(FranchiseLedgerConstants.IDEMPOTENCY_KEY_HEADER, posting.eventId())
              .headers(
                  h -> {
                    String correlationId = MDC.get(FranchiseLedgerConstants.CORRELATION_ID_MDC_KEY);
                    h.set(
                        FranchiseLedgerConstants.CORRELATION_ID_HEADER,
                        correlationId == null ? posting.eventId() : correlationId);
                  })
              .body(requestOf(posting))
              .retrieve()
              .body(JsonNode.class);
      String status =
          answer == null
              ? null
              : answer
                  .path(FranchiseLedgerConstants.RESPONSE_OBJECT_FIELD)
                  .path(FranchiseLedgerConstants.WALLET_FIELD)
                  .asText(null);
      // A payment is always sent, so only SALE_BOOKED means the Wallet journal is booked.
      return FranchiseLedgerConstants.SALE_BOOKED.equals(status)
          ? new Result(Outcome.BOOKED, status)
          : new Result(Outcome.NOT_BOOKED, status);
    } catch (RestClientResponseException e) {
      int code = e.getStatusCode().value();
      if (code == 409
          && e.getResponseBodyAsString().contains(FranchiseLedgerConstants.SALE_REFUSED_CODE)) {
        return new Result(Outcome.NOT_BOOKED, FranchiseLedgerConstants.SALE_REFUSED_CODE);
      }
      if (FranchiseLedgerConstants.REFUSALS.contains(code)) {
        return new Result(Outcome.REFUSED, "HTTP_" + code);
      }
      // 401/403 (a token problem), 5xx and the rest are not answers about the sale.
      throw new SalesLedgerUnavailableException("franchise ledger answered HTTP " + code, e);
    } catch (RestClientException e) {
      throw new SalesLedgerUnavailableException("franchise ledger unreachable", e);
    }
  }
}
