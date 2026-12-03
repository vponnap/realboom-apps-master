package com.railcab.wallet.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * A CASH sale still PENDING: the provider (driver) kept the whole gross in cash and owes the company the other parties' shares.
 *
 * @param tenantId       organization
 * @param journalId      the SALE journal
 * @param eventId        the sale's event id (its reference id)
 * @param providerUserId who kept the cash
 * @param duesCharged    the part of the company's money the sale could not take from the provider's earnings and booked to their
 *                       DRIVER_DUES instead (zero when their earnings covered it)
 * @param postedAt       when the sale was booked
 */
public record PendingCashSale(String tenantId, UUID journalId, String eventId, String providerUserId, Money duesCharged,
                              Instant postedAt) {
}
