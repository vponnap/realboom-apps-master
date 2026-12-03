package com.railcab.wallet.domain.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * A closed period: everything posted up to and including {@code periodEnd} (UTC) is frozen.
 *
 * @param id        id
 * @param tenantId  organization
 * @param periodEnd the last day of the period
 * @param closedBy  who closed it
 * @param closedAt  when
 * @param note      why or what, free text
 * @param summary   what was posted in the period (since the previous close), per app and posting type
 */
public record PeriodClose(UUID id, String tenantId, LocalDate periodEnd, String closedBy, Instant closedAt, String note,
                          List<PeriodSummaryRow> summary) {
}
