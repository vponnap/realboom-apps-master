package com.fooddelivery.customer.sales.adapter.out;

import java.util.Set;

/** Wire constants of Rider_FranchiseService's ledger posting endpoint. */
final class FranchiseLedgerConstants {

  static final String POSTINGS_PATH = "/api/v1/franchise/internal/ledger/postings";
  static final String SERVICE_TOKEN_HEADER = "X-Rider-Service-Token";
  static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
  static final String CORRELATION_ID_HEADER = "X-Correlation-ID";
  static final String CORRELATION_ID_MDC_KEY = "correlationId";

  static final String RESPONSE_OBJECT_FIELD = "responseObject";
  static final String WALLET_FIELD = "wallet";

  /** The only answer that counts as booked when a payment was sent (the posting contract). */
  static final String SALE_BOOKED = "SALE_BOOKED";

  /** 409 body code: the wallet refused the payment; the sale is tried again later. */
  static final String SALE_REFUSED_CODE = "SALE_REFUSED";

  /** Answers about the sale itself (not an outage): invalid, no plan/franchise, conflict. */
  static final Set<Integer> REFUSALS = Set.of(400, 404, 409, 422);

  private FranchiseLedgerConstants() {}
}
