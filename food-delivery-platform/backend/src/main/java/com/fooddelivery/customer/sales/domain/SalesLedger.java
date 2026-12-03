package com.fooddelivery.customer.sales.domain;

/** Port: the franchise service's ledger posting endpoint. */
public interface SalesLedger {

  /** What the franchise service did with a posting. */
  enum Outcome {
    /** Answered SALE_BOOKED: the Wallet journal with every share is booked (now or before). */
    BOOKED,
    /**
     * Answered, but not SALE_BOOKED (for example SALES_JOURNAL_DISABLED, SALE_REVERSED or a
     * credit-only status): with a payment sent, only SALE_BOOKED counts, so it is tried again.
     */
    NOT_BOOKED,
    /** Refused the sale itself (400/404/409/422): no plan or franchise yet, or invalid. */
    REFUSED
  }

  /** The answer plus the status text the franchise service gave, for the outbox row. */
  record Result(Outcome outcome, String status) {}

  /**
   * Posts the sale.
   *
   * @throws SalesLedgerUnavailableException when the franchise service cannot answer, fails (5xx)
   *     or refuses the service token (401/403)
   */
  Result post(SalePosting posting);
}
