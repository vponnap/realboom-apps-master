package com.fooddelivery.customer.sales.domain;

/** Where one delivered order's sale is in the journal outbox. */
public enum FoodSaleStatus {
  /** Waiting to be posted (or to be posted again after a backoff). */
  PENDING,
  /** The franchise service answered SALE_BOOKED: done, never sent again. */
  BOOKED,
  /** The order was cancelled or refunded before the sale was booked: never sent. */
  CANCELLED,
  /** Gave up after the configured number of attempts; needs an operator to look at it. */
  PARKED
}
