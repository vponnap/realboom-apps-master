package com.railcab.wallet.application;

import java.math.BigDecimal;

import com.railcab.wallet.MutableClock;
import com.railcab.wallet.application.view.AlertList;
import com.railcab.wallet.application.view.AlertSettingsView;
import com.railcab.wallet.application.view.AlertView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Alert;
import com.railcab.wallet.domain.model.AlertSettings;
import com.railcab.wallet.domain.model.AlertStatus;
import com.railcab.wallet.domain.model.AlertType;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.port.AlertNotifier;
import com.railcab.wallet.domain.port.AlertRepository;
import com.railcab.wallet.domain.port.AlertSignals;
import com.railcab.wallet.domain.port.SchedulerLock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Alert screen, settings validation and the scan: de-duplication, notification retry and tenant scoping. */
class AlertServiceTest {

    private static final String TENANT = "org-a";
    private final Instant now = Instant.parse("2026-10-01T08:00:00Z");
    private final MutableClock clock = new MutableClock(now);
    private final AlertRepository alerts = mock(AlertRepository.class);
    private final AlertSignals signals = mock(AlertSignals.class);
    private final AlertNotifier notifier = mock(AlertNotifier.class);
    private final SchedulerLock lock = mock(SchedulerLock.class);
    private AlertService service;

    @BeforeEach
    void setUp() {
        WalletSettings s = new WalletSettings(Money.of("1"), Money.of("1"), Money.of("1"), Duration.ofHours(1),
                Duration.ofHours(1), false, "default", 10, 10, 3, 10, Duration.ofSeconds(30));
        service = new AlertService(alerts, signals, notifier, lock, s, clock);
        when(signals.failedCheckSince(any())).thenReturn(Optional.empty());
    }

    private static CallerIdentity admin() {
        return new CallerIdentity("admin-1", "ADMIN", List.of("ADMIN"), null, TENANT, false);
    }

    private Alert alert(UUID id, Instant notifiedAt) {
        return new Alert(id, TENANT, AlertType.LOW_FLOAT, "k", "APP", "s", Money.of("5"), "msg", AlertStatus.OPEN, now,
                notifiedAt, null, null);
    }

    private static AlertSettings settings(Money low, Money large, Instant cursor, List<String> recipients) {
        return new AlertSettings(TENANT, true, recipients, low, large, cursor, "admin-1", Instant.EPOCH);
    }

    // ---- screen ----

    @Test
    void listFiltersByStatusAndRejectsUnknownStatus() {
        UUID id = UUID.randomUUID();
        when(alerts.list(TENANT, AlertStatus.OPEN, AlertConstants.LIST_LIMIT)).thenReturn(List.of(alert(id, now)));
        when(alerts.list(TENANT, null, AlertConstants.LIST_LIMIT)).thenReturn(List.of());
        when(alerts.countOpen(TENANT)).thenReturn(3L);
        AlertList open = service.list(admin(), "open");
        assertThat(open.open()).isEqualTo(3);
        assertThat(open.alerts()).extracting(AlertView::notified).containsExactly(true);
        assertThat(service.list(admin(), " ").alerts()).isEmpty();
        assertThat(service.list(admin(), null).alerts()).isEmpty();
        assertThatThrownBy(() -> service.list(admin(), "bogus")).isInstanceOf(WalletDomainException.class);
    }

    @Test
    void acknowledgeIsScopedToTheCallersOrganization() {
        UUID id = UUID.randomUUID();
        when(alerts.find(TENANT, id)).thenReturn(Optional.of(alert(id, null)));
        AlertView view = service.acknowledge(admin(), id.toString());
        assertThat(view.notified()).isFalse();
        verify(alerts).acknowledge(TENANT, id, "admin-1", now);

        UUID foreign = UUID.randomUUID();
        when(alerts.find(TENANT, foreign)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.acknowledge(admin(), foreign.toString()))
                .isInstanceOf(WalletDomainException.class)
                .satisfies(e -> assertThat(((WalletDomainException) e).errorCode()).isEqualTo(WalletErrorCode.NOT_FOUND));
        verify(alerts, never()).acknowledge(eq(TENANT), eq(foreign), anyString(), any());
        assertThatThrownBy(() -> service.acknowledge(admin(), "not-a-uuid")).isInstanceOf(WalletDomainException.class);
    }

    @Test
    void acknowledgeFailsWhenTheAlertVanishesBetweenReads() {
        UUID id = UUID.randomUUID();
        when(alerts.find(TENANT, id)).thenReturn(Optional.of(alert(id, null)), Optional.empty());
        assertThatThrownBy(() -> service.acknowledge(admin(), id.toString())).isInstanceOf(WalletDomainException.class);
    }

    // ---- settings ----

    @Test
    void settingsDefaultToOffWhenNeverSaved() {
        when(alerts.settings(TENANT)).thenReturn(null);
        AlertSettingsView v = service.settings(admin());
        assertThat(v.enabled()).isFalse();
        assertThat(v.recipients()).isEmpty();
        when(alerts.settings(TENANT)).thenReturn(settings(Money.of("10"), null, null, List.of("a@x.io")));
        assertThat(service.settings(admin()).lowFloatThreshold().value()).isEqualByComparingTo("10.00");
        assertThat(service.settings(admin()).largeTransferThreshold()).isNull();
    }

    @Test
    void saveSettingsValidatesRecipientsAndThresholds() {
        List<String> eleven = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            eleven.add("u" + i + "@x.io");
        }
        assertThatThrownBy(() -> service.saveSettings(admin(), true, eleven, null, null))
                .hasMessageContaining("At most");
        assertThatThrownBy(() -> service.saveSettings(admin(), true, List.of("not-an-email"), null, null))
                .hasMessageContaining("valid email");
        assertThatThrownBy(() -> service.saveSettings(admin(), true, List.of("a".repeat(250) + "@x.io"), null, null))
                .hasMessageContaining("valid email");
        assertThatThrownBy(() -> service.saveSettings(admin(), true, List.of(), new BigDecimal("-5"), null))
                .isInstanceOf(WalletDomainException.class);
        verify(alerts, never()).saveSettings(any());
    }

    @Test
    void turningAlertsOnStartsTheCursorAtNowButKeepsAnExistingCursorWhileOn() {
        Instant old = now.minusSeconds(3600);
        when(alerts.settings(TENANT)).thenReturn(null);
        service.saveSettings(admin(), true, java.util.Arrays.asList(" a@x.io ", "a@x.io", null, " "), new BigDecimal("10"), new BigDecimal("100"));
        ArgumentCaptor<AlertSettings> saved = ArgumentCaptor.forClass(AlertSettings.class);
        verify(alerts).saveSettings(saved.capture());
        assertThat(saved.getValue().largeTransferCursor()).isEqualTo(now);
        assertThat(saved.getValue().recipients()).containsExactly("a@x.io");

        when(alerts.settings(TENANT)).thenReturn(settings(null, null, old, List.of()));
        service.saveSettings(admin(), true, null, null, null);
        verify(alerts, org.mockito.Mockito.times(2)).saveSettings(saved.capture());
        assertThat(saved.getValue().largeTransferCursor()).isEqualTo(old);

        AlertSettings off = new AlertSettings(TENANT, false, List.of(), null, null, old, "x", old);
        when(alerts.settings(TENANT)).thenReturn(off);
        service.saveSettings(admin(), true, List.of(), null, null);
        verify(alerts, org.mockito.Mockito.times(3)).saveSettings(saved.capture());
        assertThat(saved.getValue().largeTransferCursor()).isEqualTo(now);
    }

    // ---- scan ----

    @Test
    void scanScheduledSkipsWhenAnotherInstanceHoldsTheLeaseAndReleasesOtherwise() {
        when(lock.tryAcquire(eq(AlertConstants.LOCK_ALERT_SCAN), anyLong())).thenReturn(false);
        assertThat(service.scanScheduled()).isZero();
        verify(alerts, never()).enabledSettings();

        when(lock.tryAcquire(eq(AlertConstants.LOCK_ALERT_SCAN), anyLong())).thenReturn(true);
        when(alerts.enabledSettings()).thenThrow(new IllegalStateException("db down"));
        assertThatThrownBy(() -> service.scanScheduled()).isInstanceOf(IllegalStateException.class);
        verify(lock).release(AlertConstants.LOCK_ALERT_SCAN);
    }

    @Test
    void scanRaisesEachSignalOnceAndDuplicatesAreNotCounted() {
        AlertSettings s = settings(Money.of("100"), Money.of("1000"), now.minusSeconds(60), List.of());
        when(alerts.enabledSettings()).thenReturn(List.of(s));
        when(signals.lowFloats(eq(TENANT), any(), anyInt()))
                .thenReturn(List.of(new AlertSignals.LowFloat("acc-1", "agent-1", "APP", Money.of("20"))));
        when(signals.largePostings(eq(TENANT), any(), any(), anyInt())).thenReturn(List.of(
                new AlertSignals.LargePosting("j1", "AGENT_LOAD", "APP", Money.of("5000"), now.minusSeconds(10)),
                new AlertSignals.LargePosting("j2", "AGENT_LOAD", "APP", Money.of("6000"), now.minusSeconds(90))));
        when(signals.failedCheckSince(any())).thenReturn(Optional.of(new AlertSignals.FailedCheck("run-1", 2, now)));
        when(signals.undeliveredEvents()).thenReturn(4L);
        when(alerts.insert(any())).thenReturn(true, true, false, true, true);

        assertThat(service.scan()).isEqualTo(4);

        ArgumentCaptor<Alert> raised = ArgumentCaptor.forClass(Alert.class);
        verify(alerts, org.mockito.Mockito.times(5)).insert(raised.capture());
        assertThat(raised.getAllValues()).extracting(Alert::type).containsExactly(AlertType.LOW_FLOAT,
                AlertType.LARGE_TRANSFER, AlertType.LARGE_TRANSFER, AlertType.RECONCILIATION_MISMATCH,
                AlertType.EVENTS_UNDELIVERED);
        assertThat(raised.getAllValues()).extracting(Alert::tenantId).containsOnly(TENANT);
        assertThat(raised.getAllValues().get(0).dedupeKey()).isEqualTo("LOW_FLOAT:acc-1:2026-10-01");
        verify(alerts).advanceLargeTransferCursor(TENANT, now.minusSeconds(10));
    }

    @Test
    void cursorMovesToNowWhenNoNewLargePostingAndFirstScanLooksBackOneHour() {
        AlertSettings s = settings(null, Money.of("1000"), null, List.of());
        when(alerts.enabledSettings()).thenReturn(List.of(s));
        when(signals.largePostings(eq(TENANT), any(), any(), anyInt())).thenReturn(List.of());
        assertThat(service.scan()).isZero();
        ArgumentCaptor<Instant> since = ArgumentCaptor.forClass(Instant.class);
        verify(signals).largePostings(eq(TENANT), since.capture(), any(), anyInt());
        assertThat(since.getValue()).isEqualTo(now.minus(AlertConstants.FIRST_LARGE_LOOKBACK));
        verify(alerts).advanceLargeTransferCursor(TENANT, now);
        verify(signals, never()).lowFloats(any(), any(), anyInt());
    }

    @Test
    void overlongMessageIsTruncated() {
        AlertSettings s = settings(Money.of("100"), null, null, List.of());
        when(alerts.enabledSettings()).thenReturn(List.of(s));
        when(signals.lowFloats(eq(TENANT), any(), anyInt()))
                .thenReturn(List.of(new AlertSignals.LowFloat("acc", "a".repeat(600), "APP", Money.of("1"))));
        when(alerts.insert(any())).thenReturn(true);
        service.scan();
        ArgumentCaptor<Alert> raised = ArgumentCaptor.forClass(Alert.class);
        verify(alerts).insert(raised.capture());
        assertThat(raised.getValue().message()).hasSize(AlertConstants.MAX_MESSAGE);
    }

    @Test
    void oneFailingOrganizationDoesNotStopTheOthers() {
        AlertSettings bad = new AlertSettings("org-bad", true, List.of(), Money.of("1"), null, null, "x", now);
        AlertSettings good = settings(null, null, null, List.of());
        when(alerts.enabledSettings()).thenReturn(List.of(bad, good));
        when(signals.lowFloats(eq("org-bad"), any(), anyInt())).thenThrow(new IllegalStateException("boom"));
        when(signals.undeliveredEvents()).thenReturn(1L);
        when(alerts.insert(any())).thenReturn(true);
        assertThat(service.scan()).isEqualTo(1);
    }

    @Test
    void notificationsAreSentOnceAndAFailureLeavesTheAlertForTheNextRound() {
        AlertSettings s = settings(null, null, null, List.of("ops@x.io"));
        when(alerts.enabledSettings()).thenReturn(List.of(s));
        Alert fresh = alert(UUID.randomUUID(), null);
        Alert sent = alert(UUID.randomUUID(), now);
        Alert failing = alert(UUID.randomUUID(), null);
        when(alerts.list(TENANT, AlertStatus.OPEN, AlertConstants.MAX_PER_RULE)).thenReturn(List.of(fresh, sent, failing));
        doThrow(new IllegalStateException("nms down")).when(notifier).notify(eq(failing), any());

        service.scan();

        verify(notifier).notify(fresh, List.of("ops@x.io"));
        verify(alerts).markNotified(fresh.id(), now);
        verify(notifier, never()).notify(eq(sent), any());
        verify(alerts, never()).markNotified(eq(failing.id()), any());
    }

    @Test
    void noRecipientsMeansNoNotificationAttempt() {
        when(alerts.enabledSettings()).thenReturn(List.of(settings(null, null, null, List.of())));
        service.scan();
        verify(alerts, never()).list(anyString(), any(), anyInt());
        verify(notifier, never()).notify(any(), any());
    }
}
