package com.rider.paymentservice.salesettlement.domain;

/**
 * One stored request to settle or cancel a wallet sale.
 *
 * @param id             row id (order of arrival)
 * @param eventId        the wallet sale's event id
 * @param action         settle or cancel
 * @param idempotencyKey the wallet idempotency key ({@code sale-settle:<eventId>} / {@code sale-cancel:<eventId>})
 * @param paymentId      the payment whose status change asked for it
 * @param tenantId       the payment's organization (sent as {@code X-Tenant-Id}); null when the payment has none
 * @param reason         why a sale is cancelled (null for a settlement)
 * @param attempts       failed sends so far
 */
public record SaleSettlementRequest(long id, String eventId, SaleSettlementAction action, String idempotencyKey, String paymentId,
                                    String tenantId, String reason, int attempts) {
}
