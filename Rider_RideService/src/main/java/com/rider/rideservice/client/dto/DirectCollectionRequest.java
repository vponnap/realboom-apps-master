package com.rider.rideservice.client.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.rider.rideservice.shared.Money;

/**
 * Body of Rider_PaymentService's {@code POST /api/v1/internal/payments/direct-collections}: a ride fare the rider paid to the driver
 * directly, recorded there as a CAPTURED payment (method CASH or UPI_DIRECT). The organization goes in the {@code X-Tenant-Id}
 * header, not in the body.
 *
 * @param rideId     the ride, the payment service's idempotency key for the record
 * @param customerId the rider who paid
 * @param driverId   the driver who collected the fare
 * @param amount     what was collected, {@code {code, value}}
 * @param channel    {@code CASH} or {@code UPI}
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DirectCollectionRequest(String rideId, String customerId, String driverId, Money amount, String channel) {
}
