package com.railcab.train.reconciliation.dto;

import com.railcab.train.common.money.Money;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

/**
 * A paid booking still waiting for an IRCTC outcome.
 *
 * @param bookingId  booking id
 * @param pnr        PNR, or "-" when none
 * @param capturedAt booking creation time (ISO-8601)
 * @param amount     total amount
 */
@Schema(description = "Paid booking awaiting an IRCTC outcome.")
public record ReconciliationPendingItem(Long bookingId, String pnr, String capturedAt, Money amount) {
}
