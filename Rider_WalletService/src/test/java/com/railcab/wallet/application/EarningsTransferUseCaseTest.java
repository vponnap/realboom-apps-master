package com.railcab.wallet.application;

import com.railcab.wallet.application.port.WalletReadPort;
import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.domain.port.SchedulerLock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The scheduled pass of the one-time earnings transfer: lease, every organization, keyset pages, keys, failures. */
class EarningsTransferUseCaseTest {

    private final PostingService posting = mock(PostingService.class);
    private final WalletReadPort read = mock(WalletReadPort.class);
    private final IdempotencyService idempotency = mock(IdempotencyService.class);
    private final SchedulerLock lock = mock(SchedulerLock.class);
    private final WalletSettings settings = mock(WalletSettings.class);
    private final JournalView journal = mock(JournalView.class);
    private EarningsTransferUseCase useCase;

    @BeforeEach
    void setUp() {
        when(settings.schedulerLease()).thenReturn(Duration.ofMinutes(10));
        useCase = new EarningsTransferUseCase(posting, read, idempotency, lock, settings);
    }

    @Test
    void anotherInstanceHoldingTheLeaseMeansNoPass() {
        when(lock.tryAcquire(eq(WalletApplicationConstants.LOCK_EARNINGS_TRANSFER), anyLong())).thenReturn(false);

        assertThat(useCase.runScheduled("initial", 100)).isEmpty();

        verify(read, never()).tenantsWithRideEarnings(anyInt());
        verify(lock, never()).release(anyString());
    }

    @Test
    void everyOrganizationAndEveryPageIsVisitedOnceUnderTheRunKeysAndTheLeaseIsGivenBack() {
        when(lock.tryAcquire(eq(WalletApplicationConstants.LOCK_EARNINGS_TRANSFER), anyLong())).thenReturn(true);
        when(read.tenantsWithRideEarnings(WalletApplicationConstants.MAX_EARNINGS_TRANSFER_TENANTS)).thenReturn(List.of("org-a", "org-b"));
        when(read.usersWithRideEarningsAfter(eq("org-a"), isNull(), eq(2))).thenReturn(List.of("d1", "d2"));
        when(read.usersWithRideEarningsAfter("org-a", "d2", 2)).thenReturn(List.of("d3"));
        when(read.usersWithRideEarningsAfter(eq("org-b"), isNull(), eq(2))).thenReturn(List.of());
        when(posting.transferRideEarnings(any(), anyString())).thenReturn(Optional.of(journal));

        EarningsTransferUseCase.TransferPass pass = useCase.runScheduled("initial", 2).orElseThrow();

        assertThat(pass.tenants()).isEqualTo(2);
        assertThat(pass.drivers()).isEqualTo(3);
        assertThat(pass.journals()).isEqualTo(3);
        assertThat(pass.failures()).isZero();
        ArgumentCaptor<CommandContext> ctx = ArgumentCaptor.forClass(CommandContext.class);
        verify(posting, times(3)).transferRideEarnings(ctx.capture(), anyString());
        assertThat(ctx.getAllValues()).extracting(CommandContext::idempotencyKey)
                .containsExactly("earnings-transfer:initial:d1", "earnings-transfer:initial:d2", "earnings-transfer:initial:d3");
        assertThat(ctx.getAllValues()).allSatisfy(c -> {
            assertThat(c.tenantId()).isEqualTo("org-a");
            assertThat(c.scope()).as("the internal endpoint scope, so both share keys").isEqualTo(WalletApplicationConstants.SERVICE_SCOPE);
        });
        verify(lock).release(WalletApplicationConstants.LOCK_EARNINGS_TRANSFER);
    }

    @Test
    void aFailingDriverIsCountedAndTheOthersStillMove() {
        when(lock.tryAcquire(anyString(), anyLong())).thenReturn(true);
        when(read.tenantsWithRideEarnings(anyInt())).thenReturn(List.of("org-a"));
        when(read.usersWithRideEarningsAfter(eq("org-a"), isNull(), eq(100))).thenReturn(List.of("d1", "d2"));
        when(posting.transferRideEarnings(any(), eq("d1"))).thenThrow(new IllegalStateException("lock timeout"));
        when(posting.transferRideEarnings(any(), eq("d2"))).thenReturn(Optional.of(journal));

        EarningsTransferUseCase.TransferPass pass = useCase.runScheduled("initial", 500).orElseThrow();

        assertThat(pass.failures()).isEqualTo(1);
        assertThat(pass.journals()).isEqualTo(1);
        verify(lock).release(WalletApplicationConstants.LOCK_EARNINGS_TRANSFER);
    }

    @Test
    void aDriverWithNothingLeftToMoveIsNotAJournal() {
        when(lock.tryAcquire(anyString(), anyLong())).thenReturn(true);
        when(read.tenantsWithRideEarnings(anyInt())).thenReturn(List.of("org-a"));
        when(read.usersWithRideEarningsAfter(eq("org-a"), isNull(), eq(100))).thenReturn(List.of("d1"));
        when(posting.transferRideEarnings(any(), eq("d1"))).thenReturn(Optional.empty());

        EarningsTransferUseCase.TransferPass pass = useCase.runScheduled("initial", 100).orElseThrow();

        assertThat(pass.drivers()).isEqualTo(1);
        assertThat(pass.journals()).isZero();
    }

    @Test
    void aPassNeedsARunId() {
        assertThatThrownBy(() -> useCase.runScheduled(" ", 100)).isInstanceOf(RuntimeException.class);
        verify(lock, never()).tryAcquire(anyString(), anyLong());
    }
}
