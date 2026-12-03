package com.fooddelivery.customer.sales.domain;

import java.time.Instant;

/**
 * One delivered order waiting in (or done with) the sales journal outbox.
 *
 * @param eventId the stable sale id ({@code food-order-delivered:<orderId>}), unique
 * @param orderId the order it books
 * @param status where it is
 * @param attempts how many posting attempts did not book it
 * @param nextAttemptAt when it is due next
 * @param lastOutcome why the last attempt did not book it (or the booking status)
 */
public record FoodSale(
    String eventId,
    String orderId,
    FoodSaleStatus status,
    int attempts,
    Instant nextAttemptAt,
    String lastOutcome) {}
