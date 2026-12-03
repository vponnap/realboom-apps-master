package com.railcab.wallet.adapter.in.scheduler;

import com.railcab.wallet.application.EarningsTransferUseCase;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Scheduler adapter of the one-time earnings transfer (off by default: {@code railcab.wallet.earnings-transfer.enabled}). Each pass
 * moves every organization's drivers' unspent RIDE_EARNING credits into DRIVER_EARNINGS under the configured run id, holding the
 * {@code wallet-earnings-transfer} lease so one instance runs it at a time. Once a pass ends with no failed driver this instance
 * stops; a pass repeated by another instance or after a restart moves nothing twice (keys per run id and driver). Switch it off
 * once the log shows {@code wallet.earnings-transfer.complete}.
 */
@Component
@ConditionalOnProperty(prefix = "railcab.wallet.earnings-transfer", name = "enabled", havingValue = "true")
public class EarningsTransferJob {

    private static final Logger log = LoggerFactory.getLogger(EarningsTransferJob.class);

    private final EarningsTransferUseCase transfers;
    private final EarningsTransferJobProperties properties;
    private final AtomicBoolean complete = new AtomicBoolean(false);

    public EarningsTransferJob(EarningsTransferUseCase transfers, EarningsTransferJobProperties properties) {
        this.transfers = transfers;
        this.properties = properties;
    }

    /** One pass, unless this instance already finished the move. */
    @Scheduled(initialDelayString = "${railcab.wallet.earnings-transfer.interval-ms:600000}",
            fixedDelayString = "${railcab.wallet.earnings-transfer.interval-ms:600000}")
    public void transfer() {
        if (complete.get()) {
            return;
        }
        try {
            Optional<EarningsTransferUseCase.TransferPass> pass = transfers.runScheduled(properties.runId(), properties.batchSize());
            if (pass.isPresent() && pass.get().failures() == 0) {
                complete.set(true);
                log.info("wallet.earnings-transfer.complete runId={} drivers={} journals={}", properties.runId(), pass.get().drivers(),
                        pass.get().journals());
            }
        } catch (RuntimeException e) {
            log.error("wallet.job.earnings-transfer.failed reason={}", e.getClass().getSimpleName(), e);
        }
    }

    /** @return true once a pass on this instance ended with no failed driver */
    public boolean isComplete() {
        return complete.get();
    }
}
