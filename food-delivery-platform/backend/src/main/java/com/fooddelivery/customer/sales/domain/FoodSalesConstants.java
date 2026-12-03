package com.fooddelivery.customer.sales.domain;

/**
 * Fixed values of the food sales journal (the FOOD_ORDER_DELIVERED posting to the franchise
 * ledger). Per-deployment values (tenant, app code, URLs, timings) live in {@code
 * FoodSalesJournalProperties}, not here.
 */
public final class FoodSalesConstants {

  /** The event type registered in the franchise event catalogue for a delivered food order. */
  public static final String EVENT_TYPE = "FOOD_ORDER_DELIVERED";

  /** Stable, idempotent sale id: {@code food-order-delivered:<orderId>}. */
  public static final String EVENT_ID_PREFIX = "food-order-delivered:";

  /** Why a sale was not posted yet: the order is not delivered (or not saved as delivered). */
  public static final String WAITING_DELIVERY = "WAITING_DELIVERY";

  /** Why a sale was not posted yet: neither a gateway payment nor collected cash is confirmed. */
  public static final String WAITING_PAYMENT = "WAITING_PAYMENT";

  /** A cash sale must name the provider (the restaurant owner's platform user id). */
  public static final String WAITING_PROVIDER = "WAITING_PROVIDER";

  /** The franchise service could not be reached or failed (5xx, 401/403, timeout). */
  public static final String LEDGER_UNAVAILABLE = "LEDGER_UNAVAILABLE";

  /** The order was cancelled or refunded after the sale was recorded, so nothing is posted. */
  public static final String ORDER_CANCELLED = "ORDER_CANCELLED";

  private FoodSalesConstants() {}

  /** The sale id of an order. */
  public static String eventIdOf(String orderId) {
    return EVENT_ID_PREFIX + orderId;
  }
}
