package com.railcab.franchise.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.railcab.franchise.config.SaleOutboxProperties;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.commission.LedgerStore;
import com.railcab.franchise.domain.commission.SaleOutboxStatus;
import com.railcab.franchise.domain.commission.SalePostingOutbox;
import com.railcab.franchise.domain.commission.SalePostingOutbox.QueuedSale;
import com.railcab.franchise.domain.commission.SaleRefusedException;
import com.railcab.franchise.domain.commission.WalletPosting;
import com.railcab.resilient.DownstreamUnavailableException;

/**
 * Step 11 outbox: a Wallet outage queues the paid sale (SALE_QUEUED, not booked); a later synchronous booking or the relay books it
 * once and closes the row; a refusal for good reverses the ledger event; anything else is retried with a growing wait.
 */
class SaleOutboxTest {

    private static final Instant NOW = Instant.parse("2026-11-10T08:00:00Z");

    private LedgerStore ledger;
    private WalletPosting wallet;
    private CommissionLedgerUseCase commissions;
    private SalePostingOutbox outbox;
    private SaleJournalService journal;
    private SaleOutboxRelayService relay;

    @BeforeEach
    void setUp() {
        ledger = mock(LedgerStore.class);
        wallet = mock(WalletPosting.class);
        commissions = mock(CommissionLedgerUseCase.class);
        outbox = mock(SalePostingOutbox.class);
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        journal = new SaleJournalService(ledger, wallet, commissions, outbox, clock);
        relay = new SaleOutboxRelayService(outbox, journal, new SaleOutboxProperties(10, 60, 30), clock);
        List<LedgerEntry> entries = List.of(new LedgerEntry("e1", "org-a", "f1", "evt-1", "RIDE_COMPLETED", CommissionParty.PLATFORM,
                "PLATFORM", new BigDecimal("100"), "INR", "p", 1, NOW, null));
        when(ledger.originalsOfEvent("org-a", "evt-1")).thenReturn(entries);
        when(ledger.entriesOfEvent("org-a", "evt-1")).thenReturn(entries);
    }

    private static DownstreamUnavailableException down() {
        return new DownstreamUnavailableException("wallet", DownstreamUnavailableException.Reason.TIMEOUT, null);
    }

    private static QueuedSale queued(int attempts) {
        return new QueuedSale("q1", "org-a", "evt-1", "BESTRIDE", "RIDE_COMPLETED", WalletPosting.SaleSource.WALLET, "rider-1", attempts);
    }

    @Test
    void aWalletOutageQueuesTheSaleAndAnswersQueued() {
        doThrow(down()).when(wallet).bookSale(any(), any());

        assertThat(journal.book("org-a", "evt-1", "BESTRIDE", "RIDE_COMPLETED", WalletPosting.SaleSource.WALLET, "rider-1"))
                .isEqualTo(SaleJournalUseCase.Outcome.QUEUED);

        ArgumentCaptor<QueuedSale> stored = ArgumentCaptor.forClass(QueuedSale.class);
        verify(outbox).enqueue(stored.capture(), eq(NOW));
        assertThat(stored.getValue()).extracting(QueuedSale::tenantId, QueuedSale::eventId, QueuedSale::appCode, QueuedSale::requestType,
                QueuedSale::source, QueuedSale::payerUserId).containsExactly("org-a", "evt-1", "BESTRIDE", "RIDE_COMPLETED",
                WalletPosting.SaleSource.WALLET, "rider-1");
        verify(outbox, never()).close(any(), any(), any(), any(), any());
    }

    @Test
    void theCallersRetryBooksItAndClosesTheQueuedRow() {
        assertThat(journal.book("org-a", "evt-1", "BESTRIDE", "RIDE_COMPLETED", WalletPosting.SaleSource.WALLET, "rider-1"))
                .isEqualTo(SaleJournalUseCase.Outcome.BOOKED);

        verify(outbox).close("org-a", "evt-1", SaleOutboxStatus.DELIVERED, NOW, null);
        verify(outbox, never()).enqueue(any(), any());
    }

    @Test
    void withoutAnOutboxAnOutageStillFailsTheCall() {
        SaleJournalService plain = new SaleJournalService(ledger, wallet, commissions);
        doThrow(down()).when(wallet).bookSale(any(), any());

        assertThatThrownBy(() -> plain.book("org-a", "evt-1", "BESTRIDE", "RIDE_COMPLETED", WalletPosting.SaleSource.WALLET, "rider-1"))
                .isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void theRelayBooksDueSalesFromTheLedger() {
        when(outbox.claimDue(eq(10), eq(NOW), eq(Duration.ofSeconds(60)))).thenReturn(List.of(queued(2)));
        doNothing().when(wallet).bookSale(any(), any());

        assertThat(relay.relayDue()).isEqualTo(1);

        ArgumentCaptor<WalletPosting.Sale> sale = ArgumentCaptor.forClass(WalletPosting.Sale.class);
        verify(wallet).bookSale(eq("org-a"), sale.capture());
        assertThat(sale.getValue().eventId()).isEqualTo("evt-1");
        assertThat(sale.getValue().payerUserId()).isEqualTo("rider-1");
        verify(outbox).close("org-a", "evt-1", SaleOutboxStatus.DELIVERED, NOW, null);
    }

    @Test
    void theRelayRetriesAnOutageLaterWithAGrowingWait() {
        when(outbox.claimDue(anyInt(), any(), any())).thenReturn(List.of(queued(2)));
        doThrow(down()).when(wallet).bookSale(any(), any());

        assertThat(relay.relayDue()).isZero();

        verify(outbox).retryLater(eq("org-a"), eq("q1"), eq(3), eq(NOW.plus(Duration.ofMinutes(2))), any());
        verify(outbox, never()).close(any(), any(), any(), any(), any());
    }

    @Test
    void aRefusalForGoodReversesTheEventAndClosesTheRowAsRefused() {
        when(outbox.claimDue(anyInt(), any(), any())).thenReturn(List.of(queued(0)));
        doThrow(new SaleRefusedException("INSUFFICIENT_BALANCE", "no money")).when(wallet).bookSale(any(), any());

        assertThat(relay.relayDue()).isZero();

        verify(commissions).reverse("org-a", "evt-1");
        verify(outbox).close("org-a", "evt-1", SaleOutboxStatus.REFUSED, NOW, "INSUFFICIENT_BALANCE");
        verify(outbox, never()).retryLater(any(), any(), anyInt(), any(), any());
    }

    @Test
    void aSaleReversedBeforeDeliveryIsClosedWithoutBooking() {
        LedgerEntry original = ledger.originalsOfEvent("org-a", "evt-1").get(0);
        when(ledger.entriesOfEvent("org-a", "evt-1")).thenReturn(List.of(original, original.reversal("r", "reversal:evt-1", NOW)));
        when(outbox.claimDue(anyInt(), any(), any())).thenReturn(List.of(queued(1)));

        assertThat(relay.relayDue()).isZero();

        verify(wallet, never()).bookSale(any(), any());
        verify(outbox).close("org-a", "evt-1", SaleOutboxStatus.REVERSED, NOW, null);
    }

    @Test
    void theWaitDoublesFromThirtySecondsUpToTheMaximum() {
        assertThat(relay.backoff(1)).isEqualTo(Duration.ofSeconds(30));
        assertThat(relay.backoff(2)).isEqualTo(Duration.ofMinutes(1));
        assertThat(relay.backoff(4)).isEqualTo(Duration.ofMinutes(4));
        assertThat(relay.backoff(50)).isEqualTo(Duration.ofMinutes(30));
    }
}
