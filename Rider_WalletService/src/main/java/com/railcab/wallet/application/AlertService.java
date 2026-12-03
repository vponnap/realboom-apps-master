package com.railcab.wallet.application;

import com.railcab.wallet.application.view.ViewFormat;
import java.math.BigDecimal;
import com.railcab.wallet.application.view.AlertList;
import com.railcab.wallet.application.view.AlertSettingsView;
import com.railcab.wallet.application.view.AlertView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.model.Alert;
import com.railcab.wallet.domain.model.AlertSettings;
import com.railcab.wallet.domain.model.AlertStatus;
import com.railcab.wallet.domain.model.AlertType;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.port.AlertNotifier;
import com.railcab.wallet.domain.port.AlertRepository;
import com.railcab.wallet.domain.port.AlertSignals;
import com.railcab.wallet.domain.port.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import static com.railcab.wallet.application.AlertConstants.*;

/**
 * Watches each organization's wallet for situations worth a person's attention (a low agent float, a large posting, a failed
 * ledger check, events that could not be delivered), records them once, and tells the organization's chosen recipients through
 * the notification service. A notification that cannot be handed over never loses the alert: it stays on the screen and is
 * retried on the next scan. Alerts are only read-and-record; nothing here moves money.
 */
@Service
public class AlertService {
    private static final Logger log = LoggerFactory.getLogger(AlertService.class);
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s,]+@[^@\\s,]+\\.[^@\\s,]+$");

    private final AlertRepository alerts;
    private final AlertSignals signals;
    private final AlertNotifier notifier;
    private final SchedulerLock lock;
    private final WalletSettings settings;
    private final Clock clock;

    public AlertService(AlertRepository alerts, AlertSignals signals, AlertNotifier notifier, SchedulerLock lock,
                        WalletSettings settings, Clock clock) {
        this.alerts = alerts;
        this.signals = signals;
        this.notifier = notifier;
        this.lock = lock;
        this.settings = settings;
        this.clock = clock;
    }

    // ---- screen ----------------------------------------------------------------------------------------------

    /** The organization's alerts, newest first; {@code status} OPEN/ACKNOWLEDGED or blank for all. */
    public AlertList list(CallerIdentity admin, String status) {
        AlertStatus filter = status == null || status.isBlank() ? null : Inputs.requiredEnum(AlertStatus.class, status, "status");
        List<AlertView> views = alerts.list(admin.tenantId(), filter, LIST_LIMIT).stream().map(AlertService::view).toList();
        return new AlertList(alerts.countOpen(admin.tenantId()), views);
    }

    /** Marks an alert as seen. Acknowledging twice is not an error. */
    public AlertView acknowledge(CallerIdentity admin, String id) {
        UUID alertId = parse(id);
        if (alerts.find(admin.tenantId(), alertId).isEmpty()) {
            throw new com.railcab.wallet.domain.WalletDomainException(com.railcab.wallet.domain.WalletErrorCode.NOT_FOUND, "Alert not found");
        }
        alerts.acknowledge(admin.tenantId(), alertId, admin.userId(), clock.instant());
        return alerts.find(admin.tenantId(), alertId).map(AlertService::view)
                .orElseThrow(() -> new com.railcab.wallet.domain.WalletDomainException(com.railcab.wallet.domain.WalletErrorCode.NOT_FOUND, "Alert not found"));
    }

    public AlertSettingsView settings(CallerIdentity admin) {
        AlertSettings s = alerts.settings(admin.tenantId());
        return s == null ? new AlertSettingsView(false, List.of(), null, null) : view(s);
    }

    /** Saves the settings. Turning alerts on starts checking postings from now, not from the past. */
    public AlertSettingsView saveSettings(CallerIdentity admin, boolean enabled, List<String> recipients, BigDecimal lowFloat, BigDecimal large) {
        List<String> emails = recipients == null ? List.of() : recipients.stream().filter(e -> e != null && !e.isBlank()).map(String::trim).distinct().toList();
        if (emails.size() > MAX_RECIPIENTS) {
            throw Inputs.invalid("At most " + MAX_RECIPIENTS + " recipients");
        }
        for (String email : emails) {
            if (email.length() > MAX_EMAIL_LENGTH || !EMAIL.matcher(email).matches()) {
                throw Inputs.invalid("Not a valid email address: " + email);
            }
        }
        Money low = optionalAmount(lowFloat, "lowFloatThreshold");
        Money big = optionalAmount(large, "largeTransferThreshold");
        AlertSettings before = alerts.settings(admin.tenantId());
        Instant now = clock.instant();
        // Switching alerts on (again) starts from now, so months of old postings are not raised in one go.
        boolean turnedOn = enabled && (before == null || !before.enabled());
        Instant cursor = !turnedOn && before != null && before.largeTransferCursor() != null ? before.largeTransferCursor() : now;
        AlertSettings saved = new AlertSettings(admin.tenantId(), enabled, emails, low, big, cursor, admin.userId(), now);
        alerts.saveSettings(saved);
        return view(saved);
    }

    // ---- scan ------------------------------------------------------------------------------------------------

    /** @return alerts raised this round (0 when another instance holds the lease) */
    public int scanScheduled() {
        if (!lock.tryAcquire(LOCK_ALERT_SCAN, settings.schedulerLease().toMillis())) {
            return 0;
        }
        try {
            return scan();
        } finally {
            lock.release(LOCK_ALERT_SCAN);
        }
    }

    /** Checks every organization with alerts on. @return alerts raised */
    public int scan() {
        int raised = 0;
        for (AlertSettings s : alerts.enabledSettings()) {
            try {
                raised += scanTenant(s);
            } catch (RuntimeException e) {
                log.error("wallet.alerts.scan-failed tenant={} reason={}", s.tenantId(), e.getClass().getSimpleName(), e);
            }
        }
        return raised;
    }

    private int scanTenant(AlertSettings s) {
        Instant now = clock.instant();
        String day = now.atZone(ZoneOffset.UTC).toLocalDate().toString();
        int raised = 0;
        if (s.lowFloatThreshold() != null) {
            for (AlertSignals.LowFloat f : signals.lowFloats(s.tenantId(), s.lowFloatThreshold(), MAX_PER_RULE)) {
                raised += raise(s, AlertType.LOW_FLOAT, DEDUPE_LOW_FLOAT + f.accountId() + DEDUPE_SEPARATOR + day, f.appCode(), f.ownerId(), f.balance(),
                        "Float of agent " + f.ownerId() + " is " + f.balance().value().toPlainString() + " in " + f.appCode()
                                + ", below the limit of " + s.lowFloatThreshold().value().toPlainString() + ".");
            }
        }
        if (s.largeTransferThreshold() != null) {
            Instant since = s.largeTransferCursor() != null ? s.largeTransferCursor() : now.minus(FIRST_LARGE_LOOKBACK);
            Instant latest = since;
            for (AlertSignals.LargePosting p : signals.largePostings(s.tenantId(), since, s.largeTransferThreshold(), MAX_PER_RULE)) {
                raised += raise(s, AlertType.LARGE_TRANSFER, DEDUPE_LARGE_TRANSFER + p.journalId(), p.appCode(), p.journalId(), p.amount(),
                        "A " + p.journalType() + " posting of " + p.amount().value().toPlainString() + " in " + p.appCode()
                                + " reached the limit of " + s.largeTransferThreshold().value().toPlainString() + ".");
                if (p.postedAt().isAfter(latest)) {
                    latest = p.postedAt();
                }
            }
            alerts.advanceLargeTransferCursor(s.tenantId(), latest.equals(since) ? now : latest);
        }
        var failed = signals.failedCheckSince(now.minus(FAILED_CHECK_WINDOW));
        if (failed.isPresent()) {
            raised += raise(s, AlertType.RECONCILIATION_MISMATCH, DEDUPE_RECONCILIATION + failed.get().runId(), null, failed.get().runId(), null,
                    "The nightly ledger check failed. Nothing was changed; see Reconciliation.");
        }
        long undelivered = signals.undeliveredEvents();
        if (undelivered > 0) {
            raised += raise(s, AlertType.EVENTS_UNDELIVERED, DEDUPE_EVENTS + day, null, null, null,
                    "Some wallet events could not be delivered to other services and were given up.");
        }
        retryNotifications(s);
        return raised;
    }

    private int raise(AlertSettings s, AlertType type, String key, String app, String subject, Money amount, String message) {
        Alert alert = new Alert(UUID.randomUUID(), s.tenantId(), type, key, app, subject, amount,
                message.length() > MAX_MESSAGE ? message.substring(0, MAX_MESSAGE) : message, AlertStatus.OPEN, clock.instant(),
                null, null, null);
        if (!alerts.insert(alert)) {
            return 0;
        }
        log.info("wallet.alerts.raised tenant={} type={}", s.tenantId(), type);
        return 1;
    }

    /** Sends the notification of every open alert that has none yet; a failure leaves it for the next round. */
    private void retryNotifications(AlertSettings s) {
        if (s.recipients().isEmpty()) {
            return;
        }
        for (Alert a : alerts.list(s.tenantId(), AlertStatus.OPEN, MAX_PER_RULE)) {
            if (a.notifiedAt() != null) {
                continue;
            }
            try {
                notifier.notify(a, s.recipients());
                alerts.markNotified(a.id(), clock.instant());
            } catch (RuntimeException e) {
                log.warn("wallet.alerts.notify-failed tenant={} type={} reason={}", s.tenantId(), a.type(), e.getClass().getSimpleName());
            }
        }
    }

    // ---- helpers ---------------------------------------------------------------------------------------------

    private static Money optionalAmount(BigDecimal value, String field) {
        return value == null ? null : Inputs.positiveAmount(value);
    }

    private static UUID parse(String id) {
        try {
            return UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            throw Inputs.invalid("Alert not found");
        }
    }

    private static AlertView view(Alert a) {
        return new AlertView(a.id().toString(), a.type().name(), a.appCode(), a.subjectRef(),
                ViewFormat.amount(a.amount()), a.message(), a.status().name(), a.createdAt(),
                a.notifiedAt() != null, a.acknowledgedBy(), a.acknowledgedAt());
    }

    private static AlertSettingsView view(AlertSettings s) {
        return new AlertSettingsView(s.enabled(), s.recipients(),
                ViewFormat.amount(s.lowFloatThreshold()),
                ViewFormat.amount(s.largeTransferThreshold()));
    }
}
