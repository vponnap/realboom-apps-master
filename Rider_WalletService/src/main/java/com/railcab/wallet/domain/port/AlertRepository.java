package com.railcab.wallet.domain.port;

import com.railcab.wallet.domain.model.Alert;
import com.railcab.wallet.domain.model.AlertSettings;
import com.railcab.wallet.domain.model.AlertStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Alerts and the settings that decide when they are raised. */
public interface AlertRepository {

    /** Stores a new alert; the same situation (same dedupe key) is stored once. @return true when inserted */
    boolean insert(Alert alert);

    /** An organization's alerts, newest first. {@code status} null = all. */
    List<Alert> list(String tenantId, AlertStatus status, int limit);

    long countOpen(String tenantId);

    /** One alert of the organization, or empty. */
    java.util.Optional<Alert> find(String tenantId, UUID id);

    /** Moves an OPEN alert to ACKNOWLEDGED. @return true when this call did it */
    boolean acknowledge(String tenantId, UUID id, String by, Instant at);

    void markNotified(UUID id, Instant at);

    AlertSettings settings(String tenantId);

    void saveSettings(AlertSettings settings);

    /** Remembers up to which time large postings were checked. */
    void advanceLargeTransferCursor(String tenantId, Instant cursor);

    /** Organizations with alerts switched on. */
    List<AlertSettings> enabledSettings();
}
