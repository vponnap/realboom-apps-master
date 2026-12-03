package com.matrimonial.api.service.franchise;

import com.matrimonial.api.config.FranchiseMatrimonyProperties;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.CommissionStatus;
import com.matrimonial.api.domain.franchise.FranchiseProposal;
import com.matrimonial.api.repository.FranchiseProposalRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The background retry books confirmed marriages whose success fee could not be booked, one failure never stopping the round. */
class FranchiseCommissionRetryJobTest {
    private static final Instant NOW = Instant.parse("2026-11-04T01:00:00Z");

    private FranchiseProposalRepository proposals;
    private FranchiseCommissionService commission;
    private FranchiseMatrimonyProperties properties;
    private FranchiseCommissionRetryJob job;

    @BeforeEach
    void setUp() {
        proposals = mock(FranchiseProposalRepository.class);
        commission = mock(FranchiseCommissionService.class);
        properties = new FranchiseMatrimonyProperties();
        properties.setRetryBatchSize(5);
        job = new FranchiseCommissionRetryJob(proposals, commission, properties, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static FranchiseProposal pending(String id) {
        return FranchiseProposal.builder().id(id).tenantId("org-a").commissionStatus(CommissionStatus.PENDING).build();
    }

    private void bookSucceeds() {
        doAnswer(call -> {
            ((FranchiseProposal) call.getArgument(0)).setCommissionStatus(CommissionStatus.POSTED);
            return null;
        }).when(commission).book(any());
    }

    @Test
    void booksEachPendingProposalAndSavesIt() {
        FranchiseProposal one = pending("p1");
        FranchiseProposal two = pending("p2");
        when(proposals.findByCommissionStatus(CommissionStatus.PENDING, 5)).thenReturn(List.of(one, two));
        bookSucceeds();

        assertThat(job.retryRound()).isEqualTo(2);

        verify(proposals).save(one);
        verify(proposals).save(two);
        assertThat(one.getUpdatedAt()).isEqualTo(NOW);
    }

    @Test
    void aProposalThatIsStillPendingIsNotSavedAgain() {
        when(proposals.findByCommissionStatus(CommissionStatus.PENDING, 5)).thenReturn(List.of(pending("p1")));

        assertThat(job.retryRound()).isZero();

        verify(proposals, never()).save(any());
    }

    @Test
    void oneFailureDoesNotStopTheRound() {
        FranchiseProposal broken = pending("p1");
        FranchiseProposal fine = pending("p2");
        when(proposals.findByCommissionStatus(CommissionStatus.PENDING, 5)).thenReturn(List.of(broken, fine));
        doThrow(new IllegalStateException("changed by another instance")).when(commission).book(broken);
        doAnswer(call -> {
            ((FranchiseProposal) call.getArgument(0)).setCommissionStatus(CommissionStatus.NOT_REQUIRED);
            return null;
        }).when(commission).book(fine);

        assertThat(job.retryRound()).isEqualTo(1);

        verify(proposals).save(fine);
        verify(proposals, never()).save(broken);
    }

    @Test
    void neverAsksForAZeroSizedBatch() {
        properties.setRetryBatchSize(0);
        when(proposals.findByCommissionStatus(eq(CommissionStatus.PENDING), eq(1))).thenReturn(List.of());

        assertThat(job.retryRound()).isZero();

        verify(proposals).findByCommissionStatus(CommissionStatus.PENDING, 1);
    }

    @Test
    void theScheduledEntryPointRunsARound() {
        when(proposals.findByCommissionStatus(CommissionStatus.PENDING, 5)).thenReturn(List.of());

        job.retryPending();

        verify(proposals).findByCommissionStatus(CommissionStatus.PENDING, 5);
    }
}
