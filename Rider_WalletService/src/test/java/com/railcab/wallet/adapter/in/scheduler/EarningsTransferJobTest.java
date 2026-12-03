package com.railcab.wallet.adapter.in.scheduler;

import com.railcab.wallet.application.EarningsTransferUseCase;
import com.railcab.wallet.application.EarningsTransferUseCase.TransferPass;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The one-time earnings-transfer job: stops after a clean pass, tries again after failures, a lost lease or an error. */
class EarningsTransferJobTest {

    private final EarningsTransferUseCase transfers = mock(EarningsTransferUseCase.class);
    private final EarningsTransferJobProperties properties = new EarningsTransferJobProperties(true, "initial", 50, 1000L);
    private final EarningsTransferJob job = new EarningsTransferJob(transfers, properties);

    @Test
    void aCleanPassCompletesTheMoveAndLaterRoundsDoNothing() {
        when(transfers.runScheduled("initial", 50)).thenReturn(Optional.of(new TransferPass("initial", 1, 3, 3, 0)));

        job.transfer();
        job.transfer();

        assertThat(job.isComplete()).isTrue();
        verify(transfers, times(1)).runScheduled("initial", 50);
    }

    @Test
    void aPassWithFailedDriversRunsAgain() {
        when(transfers.runScheduled("initial", 50)).thenReturn(Optional.of(new TransferPass("initial", 1, 3, 2, 1)));

        job.transfer();
        job.transfer();

        assertThat(job.isComplete()).isFalse();
        verify(transfers, times(2)).runScheduled("initial", 50);
    }

    @Test
    void aLeaseHeldElsewhereOrAnErrorLeavesItIncomplete() {
        when(transfers.runScheduled("initial", 50)).thenReturn(Optional.empty()).thenThrow(new IllegalStateException("db down"));

        job.transfer();
        job.transfer();

        assertThat(job.isComplete()).isFalse();
        verify(transfers, times(2)).runScheduled("initial", 50);
    }

    @Test
    void theSettingsHaveSafeDefaults() {
        EarningsTransferJobProperties defaults = new EarningsTransferJobProperties(false, " ", null, null);

        assertThat(defaults.enabled()).isFalse();
        assertThat(defaults.runId()).isEqualTo(EarningsTransferJobProperties.DEFAULT_RUN_ID);
        assertThat(defaults.batchSize()).isEqualTo(EarningsTransferJobProperties.DEFAULT_BATCH_SIZE);
        assertThat(defaults.intervalMs()).isEqualTo(EarningsTransferJobProperties.DEFAULT_INTERVAL_MS);
    }
}
