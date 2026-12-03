package com.fooddelivery.customer.sales.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A sale as the franchise ledger contract describes it ({@code POST
 * /api/v1/franchise/internal/ledger/postings}). Royal Food has no franchise operator per order, so
 * the franchise is resolved by the franchise service from the city (no {@code franchiseId}).
 *
 * @param tenantId the organization the sale belongs to
 * @param eventId the idempotency key ({@code food-order-delivered:<orderId>})
 * @param eventType {@code FOOD_ORDER_DELIVERED}
 * @param vertical the application code in UAM's catalogue ({@code FOOD_DELIVER_APP})
 * @param currency the gross amount's currency code
 * @param gross the order total
 * @param occurredOn the day it was delivered
 * @param providerUserId the restaurant owner's platform user id (PROVIDER share), may be null
 * @param cityCode the restaurant's city code, may be null
 * @param customerUserId the customer, so the franchise service can attribute an agent/referrer
 * @param paymentSource how it was paid
 * @param payerUserId who paid from a wallet (only for WALLET)
 */
public record SalePosting(
    String tenantId,
    String eventId,
    String eventType,
    String vertical,
    String currency,
    BigDecimal gross,
    LocalDate occurredOn,
    String providerUserId,
    String cityCode,
    String customerUserId,
    PaymentSource paymentSource,
    String payerUserId) {}
