package com.fooddelivery.customer.sales.domain;

/** The franchise ledger could not answer about a sale (outage, 5xx, token refused, timeout). */
public class SalesLedgerUnavailableException extends RuntimeException {

  public SalesLedgerUnavailableException(String message, Throwable cause) {
    super(message, cause);
  }
}
