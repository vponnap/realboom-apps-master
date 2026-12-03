package com.railcab.wallet.application;

import com.railcab.wallet.application.view.ViewFormat;
import com.railcab.wallet.application.view.PeriodCloseView;
import com.railcab.wallet.domain.model.PeriodClose;
import com.railcab.wallet.domain.model.PeriodSummaryRow;
import com.railcab.wallet.domain.port.AlertSignals;
import com.railcab.wallet.domain.port.PeriodCloseRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;

/**
 * Closes the books of an organization up to a day: the summary of what was posted since the previous close is stored once
 * and the postings in it can no longer be reversed. A day can only be closed once it is over, in order, and not while the
 * latest ledger check is failing.
 */
@Service
public class PeriodCloseService {

    private final PeriodCloseRepository closes;
    private final AlertSignals signals;
    private final Clock clock;

    public PeriodCloseService(PeriodCloseRepository closes, AlertSignals signals, Clock clock) {
        this.closes = closes;
        this.signals = signals;
        this.clock = clock;
    }

    public List<PeriodCloseView> list(CallerIdentity admin) {
        return closes.list(admin.tenantId(), WalletApplicationConstants.PERIOD_CLOSE_LIST_LIMIT).stream().map(PeriodCloseService::view).toList();
    }

    /** @param periodEnd the last day to close, yyyy-MM-dd (UTC) */
    public PeriodCloseView close(CallerIdentity admin, String periodEnd, String note) {
        LocalDate day = parse(periodEnd);
        Instant now = clock.instant();
        if (!day.isBefore(now.atZone(ZoneOffset.UTC).toLocalDate())) {
            throw Inputs.invalid("Only a day that is over can be closed");
        }
        var previous = closes.latestPeriodEnd(admin.tenantId());
        if (previous.isPresent() && !day.isAfter(previous.get())) {
            throw Inputs.invalid("Periods are closed in order; the books are already closed up to " + previous.get());
        }
        if (signals.failedCheckSince(now.minus(AlertConstants.FAILED_CHECK_WINDOW)).isPresent()) {
            throw Inputs.invalid("The latest ledger check failed. Resolve it under Reconciliation before closing a period.");
        }
        String cleanNote = note == null || note.isBlank() ? null : note.trim();
        if (cleanNote != null && cleanNote.length() > WalletApplicationConstants.PERIOD_CLOSE_MAX_NOTE) {
            throw Inputs.invalid("The note is too long");
        }
        Instant from = previous.map(d -> d.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()).orElse(null);
        Instant to = day.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        List<PeriodSummaryRow> summary = closes.summarise(admin.tenantId(), from, to);
        PeriodClose close = new PeriodClose(UUID.randomUUID(), admin.tenantId(), day, admin.userId(), now, cleanNote, summary);
        if (!closes.insert(close)) {
            throw Inputs.invalid("That day is already closed");
        }
        return view(close);
    }

    private static LocalDate parse(String value) {
        try {
            return LocalDate.parse(Inputs.required(value, "periodEnd"));
        } catch (DateTimeParseException e) {
            throw Inputs.invalid("periodEnd must be a date (yyyy-MM-dd)");
        }
    }

    private static PeriodCloseView view(PeriodClose c) {
        return new PeriodCloseView(c.id().toString(), c.periodEnd(), c.closedBy(), c.closedAt(), c.note(),
                c.summary().stream().map(r -> new PeriodCloseView.Row(r.appCode(), r.journalType(), r.count(), ViewFormat.amount(r.total()))).toList());
    }
}
