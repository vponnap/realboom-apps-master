package com.railcab.train.admin.alert.dto;

import com.railcab.train.common.money.Money;
import java.math.BigDecimal;

/**
 * One operational alert about a booking. The text is not sent: the admin screen translates {@code type}.
 *
 * @param id          stable id, {@code type:bookingId}
 * @param severity    {@code critical} or {@code warning}
 * @param type        alert type code
 * @param bookingId   booking the alert is about
 * @param clientTxnId booking's client transaction id
 * @param pnr         PNR when one was issued
 * @param amount      money involved (paid or refund amount), when known
 * @param occurredAt  last change of the booking (ISO-8601)
 */
public record TrainAlertItem(String id, String severity, String type, Long bookingId, String clientTxnId,
                             String pnr, Money amount, String occurredAt) {
}
