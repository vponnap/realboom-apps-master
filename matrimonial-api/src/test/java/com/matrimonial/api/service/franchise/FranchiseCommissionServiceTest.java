package com.matrimonial.api.service.franchise;

import com.matrimonial.api.config.FranchiseMatrimonyProperties;
import com.matrimonial.api.config.UamAuthProperties;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.CommissionStatus;
import com.matrimonial.api.domain.franchise.FranchiseProposal;
import com.matrimonial.api.domain.franchise.ProposalStage;
import com.railcab.resilient.DownstreamUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Booking a confirmed marriage's success fee: nothing when no fee is set, a keyed posting otherwise, and a failure never undoes the marriage. */
class FranchiseCommissionServiceTest {
    private static final Instant NOW = Instant.parse("2026-11-03T22:30:00Z");

    private FranchiseLedgerClient ledger;
    private FranchiseMatrimonyProperties properties;
    private UamAuthProperties uamAuth;
    private FranchiseCommissionService service;

    @BeforeEach
    void setUp() {
        ledger = mock(FranchiseLedgerClient.class);
        properties = new FranchiseMatrimonyProperties();
        uamAuth = mock(UamAuthProperties.class);
        when(uamAuth.primaryApplicationCode()).thenReturn("MATRIMONY_APP");
        service = new FranchiseCommissionService(ledger, properties, uamAuth, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static FranchiseProposal confirmed() {
        return FranchiseProposal.builder().id("prop-1").tenantId("org-a").franchiseId("fr-1").profileAId("pa").profileBId("pb")
                .stage(ProposalStage.CONFIRMED).createdBy("agent-1").build();
    }

    @Test
    void booksNothingWhileNoSuccessFeeIsSet() {
        FranchiseProposal proposal = confirmed();

        service.book(proposal);

        assertThat(proposal.getCommissionStatus()).isEqualTo(CommissionStatus.NOT_REQUIRED);
        assertThat(proposal.getCommissionError()).isNull();
        verify(ledger, never()).post(any());
    }

    @Test
    void booksTheFeeUnderAnEventIdDerivedFromTheProposal() {
        properties.setSuccessFeeAmount(new BigDecimal("5000"));
        properties.setSuccessFeeCurrency("INR");
        FranchiseProposal proposal = confirmed();

        service.book(proposal);

        ArgumentCaptor<FranchiseLedgerClient.Posting> posting = ArgumentCaptor.forClass(FranchiseLedgerClient.Posting.class);
        verify(ledger).post(posting.capture());
        FranchiseLedgerClient.Posting sent = posting.getValue();
        assertThat(sent.eventId()).isEqualTo("MARRIAGE_CONFIRMED:prop-1");
        assertThat(sent.eventType()).isEqualTo("MARRIAGE_CONFIRMED");
        assertThat(sent.tenantId()).isEqualTo("org-a");
        assertThat(sent.franchiseId()).isEqualTo("fr-1");
        assertThat(sent.vertical()).isEqualTo("MATRIMONY_APP");
        assertThat(sent.gross().value()).isEqualByComparingTo("5000");
        assertThat(sent.gross().code()).isEqualTo("INR");
        assertThat(sent.occurredOn()).isEqualTo(LocalDate.of(2026, 11, 3));
        assertThat(sent.agentUserId()).isEqualTo("agent-1");
        // the success fee is paid in cash to the agent and recorded by hand: booked from the offline sales account, agent as collector
        assertThat(sent.payment()).isEqualTo(new FranchiseLedgerClient.Payment("OFFLINE", "agent-1"));
        assertThat(proposal.getCommissionStatus()).isEqualTo(CommissionStatus.POSTED);
        assertThat(proposal.getCommissionPostedAt()).isEqualTo(NOW);
        assertThat(proposal.getCommissionError()).isNull();
    }

    @Test
    void aFailedBookingLeavesTheProposalPendingWithTheReason() {
        properties.setSuccessFeeAmount(new BigDecimal("5000"));
        when(ledger.post(any())).thenThrow(new DownstreamUnavailableException("franchise-ledger", DownstreamUnavailableException.Reason.FAILED, null));
        FranchiseProposal proposal = confirmed();

        service.book(proposal);

        assertThat(proposal.getCommissionStatus()).isEqualTo(CommissionStatus.PENDING);
        assertThat(proposal.getCommissionError()).isNotBlank();
        assertThat(proposal.getCommissionPostedAt()).isNull();
    }

    @Test
    void aSuccessFeeTheSalesJournalDidNotBookStaysPending() {
        properties.setSuccessFeeAmount(new BigDecimal("5000"));
        when(ledger.post(any())).thenThrow(new SaleNotBookedException("MARRIAGE_CONFIRMED:p1", "SALES_JOURNAL_DISABLED"));
        FranchiseProposal proposal = confirmed();

        service.book(proposal);

        assertThat(proposal.getCommissionStatus()).isEqualTo(CommissionStatus.PENDING);
        assertThat(proposal.getCommissionError()).contains("SALES_JOURNAL_DISABLED");
        assertThat(proposal.getCommissionPostedAt()).isNull();
    }

    @Test
    void aLongFailureTextIsCutToWhatTheColumnHolds() {
        properties.setSuccessFeeAmount(new BigDecimal("5000"));
        when(ledger.post(any())).thenThrow(new IllegalStateException("x".repeat(2000)));
        FranchiseProposal proposal = confirmed();

        service.book(proposal);

        assertThat(proposal.getCommissionError()).hasSize(FranchiseMatrimonyConstants.MAX_ERROR_LENGTH);
    }

    @Test
    void aSuccessfulRetryClearsAnEarlierError() {
        properties.setSuccessFeeAmount(new BigDecimal("5000"));
        FranchiseProposal proposal = confirmed();
        proposal.setCommissionStatus(CommissionStatus.PENDING);
        proposal.setCommissionError("was down");

        service.book(proposal);

        assertThat(proposal.getCommissionStatus()).isEqualTo(CommissionStatus.POSTED);
        assertThat(proposal.getCommissionError()).isNull();
    }
}
