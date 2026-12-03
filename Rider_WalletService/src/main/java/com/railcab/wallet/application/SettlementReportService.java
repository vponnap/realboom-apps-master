package com.railcab.wallet.application;

import com.railcab.wallet.domain.model.Alert;
import com.railcab.wallet.domain.model.AlertStatus;
import com.railcab.wallet.domain.model.AlertType;
import com.railcab.wallet.domain.model.PendingSalesSummary;
import com.railcab.wallet.domain.port.AlertRepository;
import com.railcab.wallet.domain.port.JournalRepository;
import com.railcab.wallet.domain.port.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static com.railcab.wallet.application.AlertConstants.*;
import static com.railcab.wallet.application.WalletApplicationConstants.LOCK_SETTLEMENT_REPORT;

/**
 * Reports sales still PENDING after {@code railcab.wallet.settlement.stale-after} (default three days): money a gateway never
 * confirmed or cash nobody handed over, whose earnings are stuck in pending accounts. Each organization and app with such sales gets
 * one STALE_SETTLEMENT wallet alert a day (shown on the alerts screen and notified by the alert scan to the organization's
 * recipients). Read and record only: nothing is settled or cancelled here.
 */
@Service
public class SettlementReportService {

    private static final Logger log = LoggerFactory.getLogger(SettlementReportService.class);

    private final JournalRepository journals;
    private final AlertRepository alerts;
    private final SchedulerLock lock;
    private final WalletSettings walletSettings;
    private final SettlementSettings settlement;
    private final Clock clock;

    public SettlementReportService(JournalRepository journals, AlertRepository alerts, SchedulerLock lock, WalletSettings walletSettings,
                                   SettlementSettings settlement, Clock clock) {
        this.journals = journals;
        this.alerts = alerts;
        this.lock = lock;
        this.walletSettings = walletSettings;
        this.settlement = settlement;
        this.clock = clock;
    }

    /** @return the groups reported this round, or empty when another instance holds the lease */
    public List<PendingSalesSummary> runScheduled() {
        if (!lock.tryAcquire(LOCK_SETTLEMENT_REPORT, walletSettings.schedulerLease().toMillis())) {
            return List.of();
        }
        try {
            return run();
        } finally {
            lock.release(LOCK_SETTLEMENT_REPORT);
        }
    }

    /** Lists the stale PENDING sales per organization and app and raises one alert per group and day. */
    public List<PendingSalesSummary> run() {
        Instant now = clock.instant();
        String day = now.atZone(ZoneOffset.UTC).toLocalDate().toString();
        List<PendingSalesSummary> stale = journals.pendingSalesBefore(now.minus(settlement.staleAfter()), MAX_STALE_GROUPS);
        int raised = 0;
        for (PendingSalesSummary group : stale) {
            log.warn("wallet.settlement.stale tenant={} app={} sales={} total={} oldest={}", group.tenantId(), group.appCode(),
                    group.count(), group.total(), group.oldest());
            String message = group.count() + " sale(s) in " + group.appCode() + " worth " + group.total().value().toPlainString()
                    + " have waited for their money since " + group.oldest() + " (more than " + settlement.staleAfter()
                    + "). Settle or cancel them.";
            Alert alert = new Alert(UUID.randomUUID(), group.tenantId(), AlertType.STALE_SETTLEMENT,
                    DEDUPE_STALE_SETTLEMENT + group.appCode() + DEDUPE_SEPARATOR + day, group.appCode(), group.appCode(), group.total(),
                    message.length() > MAX_MESSAGE ? message.substring(0, MAX_MESSAGE) : message, AlertStatus.OPEN, now, null, null, null);
            if (alerts.insert(alert)) {
                raised++;
            }
        }
        log.info("wallet.settlement.report groups={} alerts-raised={}", stale.size(), raised);
        return stale;
    }
}
