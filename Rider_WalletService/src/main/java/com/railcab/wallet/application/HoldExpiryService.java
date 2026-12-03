package com.railcab.wallet.application;

import com.railcab.wallet.domain.port.HoldRepository;
import com.railcab.wallet.domain.port.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

/** Releases OPEN holds whose expiry passed (one HOLD_RELEASE journal each, key {@code EXPIRE:<holdId>}). */
@Service
public class HoldExpiryService {

    private static final Logger log = LoggerFactory.getLogger(HoldExpiryService.class);

    private final HoldRepository holds;
    private final PostingService posting;
    private final SchedulerLock lock;
    private final WalletSettings settings;
    private final Clock clock;

    public HoldExpiryService(HoldRepository holds, PostingService posting, SchedulerLock lock, WalletSettings settings,
                             Clock clock) {
        this.holds = holds;
        this.posting = posting;
        this.lock = lock;
        this.settings = settings;
        this.clock = clock;
    }

    /** @return number of holds released this round (0 when another instance holds the lease) */
    public int runScheduled() {
        if (!lock.tryAcquire(WalletApplicationConstants.LOCK_HOLD_EXPIRY, settings.schedulerLease().toMillis())) {
            return 0;
        }
        try {
            return releaseExpired();
        } finally {
            lock.release(WalletApplicationConstants.LOCK_HOLD_EXPIRY);
        }
    }

    /** Releases one batch of expired holds; one failing hold does not stop the others. */
    public int releaseExpired() {
        List<UUID> expired = holds.findExpiredOpen(clock.instant(), settings.holdExpiryBatchSize());
        int released = 0;
        for (UUID holdId : expired) {
            try {
                if (posting.expireHold(holdId).isPresent()) {
                    released++;
                }
            } catch (RuntimeException e) {
                log.warn("wallet.hold-expiry.failed hold={} reason={}", holdId, e.getClass().getSimpleName());
            }
        }
        if (released > 0) {
            log.info("wallet.hold-expiry.released count={}", released);
        }
        return released;
    }
}
