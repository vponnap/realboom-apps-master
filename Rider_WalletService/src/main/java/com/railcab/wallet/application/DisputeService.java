package com.railcab.wallet.application;

import com.railcab.wallet.application.view.ViewFormat;
import java.math.BigDecimal;
import com.railcab.wallet.application.view.DisputeView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Dispute;
import com.railcab.wallet.domain.model.DisputeOutcome;
import com.railcab.wallet.domain.model.DisputeStatus;
import com.railcab.wallet.domain.model.Journal;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.port.DisputeRepository;
import com.railcab.wallet.domain.port.JournalRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

/**
 * Disputes about postings and balances. One administrator raises, a different one resolves: rejecting (no money moves),
 * reversing the disputed posting, or writing off cash a staff member holds. Claiming the dispute and posting the money happen
 * in one transaction, so a refused posting leaves the dispute open and two people can never both resolve it.
 */
@Service
public class DisputeService {

    private final DisputeRepository disputes;
    private final JournalRepository journals;
    private final AdminLedgerUseCase ledger;
    private final IdempotencyService idempotency;
    private final Clock clock;
    private final TransactionTemplate tx;

    public DisputeService(DisputeRepository disputes, JournalRepository journals, AdminLedgerUseCase ledger,
                          IdempotencyService idempotency, Clock clock, PlatformTransactionManager transactionManager) {
        this.disputes = disputes;
        this.journals = journals;
        this.ledger = ledger;
        this.idempotency = idempotency;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
    }

    /** The organization's disputes, newest first; {@code status} OPEN/RESOLVED or blank for all. */
    public List<DisputeView> list(CallerIdentity admin, String status) {
        DisputeStatus filter = status == null || status.isBlank() ? null : Inputs.requiredEnum(DisputeStatus.class, status, "status");
        return disputes.list(admin.tenantId(), filter, WalletApplicationConstants.DISPUTE_LIST_LIMIT).stream().map(DisputeService::view).toList();
    }

    /** Raises a dispute about a posting, a person, or both. The same key by the same person is the same dispute. */
    public DisputeView raise(CallerIdentity admin, String idempotencyKey, String journalId, String subjectUserId, BigDecimal amount, String reason) {
        String key = idempotency.requireKey(idempotencyKey);
        var existing = disputes.findByKey(admin.tenantId(), admin.userId(), key);
        if (existing.isPresent()) {
            return view(existing.get());
        }
        UUID journal = journalId == null || journalId.isBlank() ? null : Inputs.pathId(journalId, "Journal");
        String subject = blankToNull(subjectUserId);
        if (journal == null && subject == null) {
            throw Inputs.invalid("Name the posting or the person the dispute is about");
        }
        if (journal != null) {
            Journal j = journals.findById(journal).filter(x -> x.tenantId().equals(admin.tenantId()))
                    .orElseThrow(() -> new WalletDomainException(WalletErrorCode.NOT_FOUND, "Journal not found"));
            if (subject == null) {
                subject = j.subjectUserId();
            }
        }
        String cleanReason = Inputs.required(reason, "reason").trim();
        if (cleanReason.length() > WalletApplicationConstants.DISPUTE_MAX_TEXT) {
            throw Inputs.invalid("The reason is too long");
        }
        Money money = amount == null ? null : Inputs.positiveAmount(amount);
        Dispute dispute = new Dispute(UUID.randomUUID(), admin.tenantId(), journal, subject, money, cleanReason, DisputeStatus.OPEN, null, null,
                admin.userId(), clock.instant(), key, null, null, null);
        disputes.insert(dispute);
        return view(disputes.findByKey(admin.tenantId(), admin.userId(), key).orElse(dispute));
    }

    /**
     * Resolves a dispute.
     *
     * @param outcome REJECTED, REVERSED or WRITTEN_OFF
     * @param appCode the app of a write-off
     * @param amount  the amount of a write-off
     */
    public DisputeView resolve(CallerIdentity admin, String id, String outcome, String note, String appCode, BigDecimal amount) {
        UUID disputeId = Inputs.pathId(id, "Dispute");
        DisputeOutcome result = Inputs.requiredEnum(DisputeOutcome.class, outcome, "outcome");
        String cleanNote = Inputs.required(note, "note").trim();
        if (cleanNote.length() > WalletApplicationConstants.DISPUTE_MAX_TEXT) {
            throw Inputs.invalid("The note is too long");
        }
        Dispute dispute = disputes.findById(admin.tenantId(), disputeId)
                .orElseThrow(() -> new WalletDomainException(WalletErrorCode.NOT_FOUND, "Dispute not found"));
        if (dispute.status() != DisputeStatus.OPEN) {
            throw Inputs.invalid("This dispute is already resolved");
        }
        if (result != DisputeOutcome.REJECTED && dispute.raisedBy().equals(admin.userId())) {
            throw new WalletDomainException(WalletErrorCode.FOUR_EYES_REQUIRED,
                    "A different administrator must resolve a dispute you raised when money moves");
        }
        String key = WalletApplicationConstants.DISPUTE_KEY_PREFIX + disputeId;
        tx.executeWithoutResult(status -> {
            if (!disputes.resolve(admin.tenantId(), disputeId, result, cleanNote, admin.userId(), clock.instant())) {
                throw Inputs.invalid("This dispute is already resolved");
            }
            String note2 = cleanNote + " [dispute " + disputeId + "]";
            switch (result) {
                case REJECTED -> {
                }
                case REVERSED -> {
                    if (dispute.journalId() == null) {
                        throw Inputs.invalid("Only a dispute about a posting can be reversed");
                    }
                    var reversal = ledger.reverse(admin, key, disputeId.toString(), new WalletCommands.Reversal(dispute.journalId().toString(), note2));
                    disputes.attachJournal(disputeId, UUID.fromString(reversal.journalId()));
                }
                case WRITTEN_OFF -> {
                    String collector = dispute.subjectUserId();
                    if (collector == null) {
                        throw Inputs.invalid("Name the person whose cash is written off");
                    }
                    var written = ledger.writeOff(admin, key, disputeId.toString(), new WalletCommands.WriteOff(collector, amount, appCode, note2));
                    disputes.attachJournal(disputeId, UUID.fromString(written.journalId()));
                }
            }
        });
        return view(disputes.findById(admin.tenantId(), disputeId).orElseThrow());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static DisputeView view(Dispute d) {
        return new DisputeView(d.id().toString(), d.journalId() == null ? null : d.journalId().toString(), d.subjectUserId(),
                ViewFormat.amount(d.amount()), d.reason(), d.status().name(),
                d.outcome() == null ? null : d.outcome().name(), d.outcomeNote(), d.raisedBy(), d.raisedAt(), d.resolvedBy(),
                d.resolvedAt(), d.resolutionJournalId() == null ? null : d.resolutionJournalId().toString());
    }
}
