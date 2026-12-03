package com.railcab.train.admin.tdr.dto;

import com.railcab.train.common.money.Money;
import java.math.BigDecimal;

/**
 * One filed (or in-flight) TDR request.
 *
 * @param id           row id
 * @param bookingId    booking the TDR belongs to
 * @param clientTxnId  booking's client transaction id
 * @param tdrReference agent-side TDR id sent to IRCTC
 * @param reasonIndex  IRCTC TDR reason index
 * @param remarks      reason recorded when an admin filed it, else null
 * @param status       TDR status (TDR_PENDING_VERIFICATION, FILED, REJECTED, MANUAL_REVIEW)
 * @param refundAmount refund IRCTC reported, when known
 * @param filedBy      UAM id of the actor that filed it
 * @param createdAt    when the request was first recorded (ISO-8601)
 * @param updatedAt    last status change (ISO-8601)
 */
public record TdrFilingItem(Long id, Long bookingId, String clientTxnId, String tdrReference, String reasonIndex,
                            String remarks, String status, Money refundAmount, String filedBy,
                            String createdAt, String updatedAt) {
}
