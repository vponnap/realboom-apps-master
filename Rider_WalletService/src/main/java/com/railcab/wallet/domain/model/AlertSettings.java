package com.railcab.wallet.domain.model;

import java.time.Instant;
import java.util.List;

/**
 * An organization's alert settings.
 *
 * @param tenantId               organization
 * @param enabled                false stops scanning and notifying
 * @param recipients             email addresses told about each new alert
 * @param lowFloatThreshold      an agent float below this raises an alert; null = off
 * @param largeTransferThreshold a single posting at or above this raises an alert; null = off
 * @param largeTransferCursor    postings up to this time were already checked
 * @param updatedBy              who last changed them
 * @param updatedAt              when
 */
public record AlertSettings(String tenantId, boolean enabled, List<String> recipients, Money lowFloatThreshold,
                            Money largeTransferThreshold, Instant largeTransferCursor, String updatedBy, Instant updatedAt) {
}
