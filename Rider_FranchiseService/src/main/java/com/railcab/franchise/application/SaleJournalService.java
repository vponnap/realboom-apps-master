package com.railcab.franchise.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.commission.SaleOutboxStatus;
import com.railcab.franchise.domain.commission.SalePostingOutbox;
import com.railcab.resilient.DownstreamUnavailableException;

import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.commission.LedgerStore;
import com.railcab.franchise.domain.commission.SaleRefusedException;
import com.railcab.franchise.domain.commission.SaleShares;
import com.railcab.franchise.domain.commission.WalletPosting;
import com.railcab.franchise.domain.commission.WalletPosting.SaleShare;

/**
 * Books a posted ledger event as one Wallet SALE journal with every party's share (docs/OPERATING_MODEL_DESIGN.md, section 6):
 * the event's own ledger entries are the shares, so the wallet and the ledger always say the same. A share booked to a role and not
 * to a person (its reference is the party's own name) goes to the wallet as unassigned. A reversed event books nothing. When the
 * wallet refuses a sale for good (the payer cannot pay) the ledger event is reversed too, so the two stay in step.
 */
@Service
public class SaleJournalService implements SaleJournalUseCase {

    private static final Logger log = LoggerFactory.getLogger(SaleJournalService.class);

    private final LedgerStore ledger;
    private final WalletPosting wallet;
    private final CommissionLedgerUseCase commissions;
    private final SalePostingOutbox outbox;
    private final Clock clock;

    /** Without the outbox: a Wallet outage fails the call (tests of the journal alone). */
    public SaleJournalService(LedgerStore ledger, WalletPosting wallet, CommissionLedgerUseCase commissions) {
        this(ledger, wallet, commissions, null, Clock.systemUTC());
    }

    @Autowired
    public SaleJournalService(LedgerStore ledger, WalletPosting wallet, CommissionLedgerUseCase commissions, SalePostingOutbox outbox,
                              Clock clock) {
        this.ledger = ledger;
        this.wallet = wallet;
        this.commissions = commissions;
        this.outbox = outbox;
        this.clock = clock;
    }

    /**
     * Books the sale synchronously when Wallet answers. When Wallet cannot be reached the sale is stored in the outbox and answered
     * {@link Outcome#QUEUED} (not booked yet): the relay books it later, and the caller's retry books it now or answers QUEUED
     * again. Wallet is idempotent on the event id, so a sale the relay and a retry both send is booked once.
     */
    @Override
    public Outcome book(String tenantId, String eventId, String appCode, String requestType, WalletPosting.SaleSource source,
                        String payerUserId) {
        return book(tenantId, eventId, appCode, requestType, source, payerUserId, null);
    }

    /** As {@link #book(String, String, String, String, WalletPosting.SaleSource, String)}, passing the collection channel through. */
    @Override
    public Outcome book(String tenantId, String eventId, String appCode, String requestType, WalletPosting.SaleSource source,
                        String payerUserId, String channel) {
        SalePostingOutbox.QueuedSale queued = new SalePostingOutbox.QueuedSale(UUID.randomUUID().toString(), tenantId, eventId, appCode,
                requestType, source, payerUserId, 0, channel);
        try {
            return deliver(queued);
        } catch (DownstreamUnavailableException e) {
            if (outbox == null) {
                throw e;
            }
            outbox.enqueue(queued, clock.instant());
            log.warn("franchise.sale.queued eventId={} reason={}", eventId, e.getMessage());
            return Outcome.QUEUED;
        }
    }

    /**
     * Books one sale from the event's ledger entries and closes its outbox row (if any): BOOKED, or REVERSED when the event was
     * reversed meanwhile. Used by {@link #book} and by the relay.
     *
     * @throws SaleRefusedException          when Wallet refuses for good; the ledger event has then been reversed
     * @throws DownstreamUnavailableException when Wallet cannot be reached; nothing changed
     */
    Outcome deliver(SalePostingOutbox.QueuedSale sale) {
        String tenantId = sale.tenantId();
        String eventId = sale.eventId();
        List<LedgerEntry> originals = ledger.originalsOfEvent(tenantId, eventId);
        if (originals.isEmpty() || ledger.entriesOfEvent(tenantId, eventId).size() != originals.size()) {
            log.info("franchise.sale.skipped.reversed eventId={}", eventId);
            closeOutbox(tenantId, eventId, SaleOutboxStatus.REVERSED, null);
            return Outcome.REVERSED;
        }
        // v2 shape: the owner's share to the franchise's earnings, the agent's to the agent's earnings (SaleShares)
        List<SaleShare> shares = originals.stream().map(SaleShares::of).toList();
        BigDecimal gross = shares.stream().map(SaleShare::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        try {
            // every entry of one event is booked in the sale's currency
            wallet.bookSale(tenantId, new WalletPosting.Sale(sale.appCode(), sale.requestType(), eventId, gross, sale.source(),
                    sale.payerUserId(), shares, originals.get(0).currency(), sale.channel()));
        } catch (SaleRefusedException e) {
            log.warn("franchise.sale.refused eventId={} code={}; reversing the ledger event", eventId, e.walletErrorCode());
            commissions.reverse(tenantId, eventId);
            closeOutbox(tenantId, eventId, SaleOutboxStatus.REFUSED, e.walletErrorCode());
            throw e;
        }
        closeOutbox(tenantId, eventId, SaleOutboxStatus.DELIVERED, null);
        return Outcome.BOOKED;
    }

    private void closeOutbox(String tenantId, String eventId, SaleOutboxStatus status, String reason) {
        if (outbox != null) {
            outbox.close(tenantId, eventId, status, clock.instant(), reason);
        }
    }

    @Override
    public void refund(String tenantId, String saleEventId, String refundEventId, String appCode) {
        List<LedgerEntry> parts = ledger.entriesOfEvent(tenantId, refundEventId);
        if (parts.isEmpty()) {
            throw new IllegalStateException("The refund " + refundEventId + " has no ledger entries");
        }
        List<SaleShare> shares = parts.stream().map(SaleShares::of)
                .map(s -> new SaleShare(s.party(), s.userId(), s.amount().negate(), s.partyType())).toList();
        BigDecimal amount = shares.stream().map(SaleShare::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        wallet.refundSale(tenantId, new WalletPosting.SaleRefund(appCode, saleEventId, refundEventId, amount, shares,
                parts.get(0).currency()));
        log.info("franchise.sale.refunded saleEventId={} refundEventId={}", saleEventId, refundEventId);
    }
}
