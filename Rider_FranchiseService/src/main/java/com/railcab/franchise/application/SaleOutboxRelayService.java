package com.railcab.franchise.application;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.railcab.franchise.config.SaleOutboxProperties;
import com.railcab.franchise.domain.commission.SalePostingOutbox;
import com.railcab.franchise.domain.commission.SaleRefusedException;

/**
 * Delivers the paid sales stored in the outbox while Wallet was unreachable (docs/FRANCHISE_PLAN.md, step 11). Each claimed sale is
 * booked from its ledger entries exactly as a synchronous posting would; Wallet is idempotent on the event id, so a sale the caller's
 * retry already booked is answered as a replay. A refusal for good reverses the ledger event; anything else is tried again later,
 * the wait doubling from 30 seconds up to {@code franchise.sale-outbox.max-backoff-minutes}.
 */
@Service
public class SaleOutboxRelayService {

    private static final Logger log = LoggerFactory.getLogger(SaleOutboxRelayService.class);
    private static final Duration FIRST_BACKOFF = Duration.ofSeconds(30);
    private static final int MAX_DOUBLINGS = 16;

    private final SalePostingOutbox outbox;
    private final SaleJournalService journal;
    private final SaleOutboxProperties properties;
    private final Clock clock;

    public SaleOutboxRelayService(SalePostingOutbox outbox, SaleJournalService journal, SaleOutboxProperties properties, Clock clock) {
        this.outbox = outbox;
        this.journal = journal;
        this.properties = properties;
        this.clock = clock;
    }

    /** One relay run: claims due sales under a lease and books them. @return how many were booked */
    public int relayDue() {
        List<SalePostingOutbox.QueuedSale> due = outbox.claimDue(properties.batchSize(), clock.instant(),
                Duration.ofSeconds(properties.leaseSeconds()));
        int booked = 0;
        for (SalePostingOutbox.QueuedSale sale : due) {
            try {
                if (journal.deliver(sale) == SaleJournalUseCase.Outcome.BOOKED) {
                    booked++;
                    log.info("franchise.sale-outbox.booked eventId={} attempts={}", sale.eventId(), sale.attempts() + 1);
                }
            } catch (SaleRefusedException e) {
                // closed as REFUSED by the journal, which reversed the ledger event
                log.warn("franchise.sale-outbox.refused eventId={} code={}", sale.eventId(), e.walletErrorCode());
            } catch (RuntimeException e) {
                // Wallet still down, or an unexpected answer: keep it and try again later (a relay never drops a sale)
                int attempts = sale.attempts() + 1;
                outbox.retryLater(sale.tenantId(), sale.id(), attempts, clock.instant().plus(backoff(attempts)), e.getMessage());
                log.warn("franchise.sale-outbox.retry eventId={} attempts={} reason={}", sale.eventId(), attempts, e.getMessage());
            }
        }
        return booked;
    }

    /** 30 seconds after the first failure, doubling each time, at most the configured maximum. */
    Duration backoff(int attempts) {
        int doublings = Math.min(Math.max(attempts - 1, 0), MAX_DOUBLINGS);
        Duration wait = FIRST_BACKOFF.multipliedBy(1L << doublings);
        Duration max = Duration.ofMinutes(properties.maxBackoffMinutes());
        return wait.compareTo(max) > 0 ? max : wait;
    }
}
