package com.railcab.wallet.application;

import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.port.JournalRepository;
import com.railcab.wallet.domain.port.PeriodCloseRepository;
import org.springframework.stereotype.Component;

import java.time.ZoneOffset;
import java.util.UUID;

/** Refuses to change what lies in a closed period. */
@Component
public class PeriodGuard {

    private final PeriodCloseRepository closes;
    private final JournalRepository journals;

    @org.springframework.beans.factory.annotation.Autowired
    public PeriodGuard(PeriodCloseRepository closes, JournalRepository journals) {
        this.closes = closes;
        this.journals = journals;
    }

    private PeriodGuard() {
        this.closes = null;
        this.journals = null;
    }

    /** A guard that never refuses (for callers without period closing). */
    public static PeriodGuard none() {
        return new PeriodGuard();
    }

    /** Throws PERIOD_CLOSED when the journal was posted on or before the organization's latest closing day. */
    public void requireOpen(String tenantId, UUID journalId) {
        if (closes == null) {
            return;
        }
        var end = closes.latestPeriodEnd(tenantId);
        if (end.isEmpty()) {
            return;
        }
        journals.findById(journalId).filter(j -> tenantId.equals(j.tenantId())).ifPresent(j -> {
            if (j.postedAt().isBefore(end.get().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant())) {
                throw new WalletDomainException(WalletErrorCode.PERIOD_CLOSED,
                        "This posting belongs to a period that was closed on " + end.get() + " and can no longer be reversed");
            }
        });
    }
}
