package com.fooddelivery.customer.sales.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

/**
 * What the journal needs to know about one order when it posts its sale, read fresh at posting
 * time.
 *
 * @param orderId the order
 * @param state whether it is delivered, still on its way, or cancelled/refunded
 * @param paymentSource how it was paid, or null while no payment is confirmed (gateway payment not
 *     successful and cash not collected)
 * @param total the order total the customer paid (the sale's gross)
 * @param customerUserId the customer's account id in this product
 * @param providerUserId the restaurant owner's platform (UAM) user id, or null when not linked
 * @param cityCode the restaurant's city code, or null when unknown
 * @param deliveredAt when it was delivered (falls back to the order's last update)
 */
public record OrderSaleFacts(
    String orderId,
    State state,
    PaymentSource paymentSource,
    BigDecimal total,
    String customerUserId,
    String providerUserId,
    String cityCode,
    Instant deliveredAt) {

  /** Where the order is, as far as the sale is concerned. */
  public enum State {
    DELIVERED,
    NOT_DELIVERED,
    CANCELLED
  }

  /** Port: reads the facts of an order (empty when the order does not exist). */
  public interface Source {
    Optional<OrderSaleFacts> of(String orderId);
  }
}
