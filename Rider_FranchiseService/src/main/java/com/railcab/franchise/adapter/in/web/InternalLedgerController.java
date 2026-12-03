package com.railcab.franchise.adapter.in.web;




import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.railcab.franchise.common.money.PositiveMoney;
import com.railcab.franchise.common.money.Money;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.application.CommissionLedgerUseCase;
import com.railcab.franchise.application.CommissionLedgerUseCase.PostCommand;
import com.railcab.franchise.application.CommissionLedgerUseCase.Posting;
import com.railcab.franchise.application.CommissionSettlementUseCase;
import com.railcab.franchise.application.FranchiseUseCase;
import com.railcab.franchise.application.PostingFranchiseUseCase;
import com.railcab.franchise.application.PostingPartiesUseCase;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.SaleOperatorType;
import com.railcab.franchise.domain.commission.WalletPosting;
import com.railcab.franchise.application.SaleJournalUseCase;
import com.railcab.franchise.config.SaleJournalProperties;
import org.springframework.beans.factory.annotation.Autowired;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Where other services book a business event against a franchise's commission ledger (shadow mode: nothing is paid). Reachable
 * with the shared service token only and blocked at the gateway. The caller names the organization and, for a franchise sale, the
 * franchise (none: a company-run sale); the owner
 * of the franchise is taken from the franchise record, never from the caller, so a service cannot book the owner's share to
 * someone else. Posting the same event id again stores nothing new, so a caller may safely repeat a call that timed out. When
 * wallet credits are switched on ({@code franchise.wallet.enabled}) the people's shares are also credited to their wallets
 * (Rider_WalletService is the only writer of balances); until then the ledger stays in shadow mode.
 */
@RestController
@RequestMapping(WebConstants.INTERNAL_BASE + "/ledger")
@Tag(name = "Franchise ledger (internal)", description = "Service-to-service posting of business events to the commission ledger.")
public class InternalLedgerController {

    private final CommissionLedgerUseCase ledger;
    private final FranchiseUseCase franchises;
    private final CommissionSettlementUseCase settlement;
    private final SaleJournalUseCase sales;
    private final boolean salesJournal;
    private final PostingPartiesUseCase parties;
    private final PostingFranchiseUseCase postingFranchises;

    /** Without the sale journal: a posting that carries a payment is refused with SALES_JOURNAL_DISABLED. */
    public InternalLedgerController(CommissionLedgerUseCase ledger, FranchiseUseCase franchises, CommissionSettlementUseCase settlement) {
        this(ledger, franchises, settlement, null, new SaleJournalProperties(false));
    }

    /** Without the event type check and the attribution look-up (tests of the journal alone). */
    public InternalLedgerController(CommissionLedgerUseCase ledger, FranchiseUseCase franchises, CommissionSettlementUseCase settlement,
                                    SaleJournalUseCase sales, SaleJournalProperties salesJournal) {
        this(ledger, franchises, settlement, sales, salesJournal, null);
    }

    /** Without the driver's franchise: the franchise the caller names is the one the sale is shared under. */
    public InternalLedgerController(CommissionLedgerUseCase ledger, FranchiseUseCase franchises, CommissionSettlementUseCase settlement,
                                    SaleJournalUseCase sales, SaleJournalProperties salesJournal, PostingPartiesUseCase parties) {
        this(ledger, franchises, settlement, sales, salesJournal, parties, null);
    }

    /** @param postingFranchises picks the driver's own franchise over the one the caller names (D9); null: the caller's */
    @Autowired
    public InternalLedgerController(CommissionLedgerUseCase ledger, FranchiseUseCase franchises, CommissionSettlementUseCase settlement,
                                    SaleJournalUseCase sales, SaleJournalProperties salesJournal, PostingPartiesUseCase parties,
                                    PostingFranchiseUseCase postingFranchises) {
        this.postingFranchises = postingFranchises;
        this.parties = parties;
        this.ledger = ledger;
        this.franchises = franchises;
        this.settlement = settlement;
        this.sales = sales;
        this.salesJournal = salesJournal.enabled() && sales != null;
    }

    /**
     * How a sale was paid, so it is booked as one Wallet journal with every party's share: WALLET (the payer's wallet, {@code payerUserId}
     * required), GATEWAY (the payment gateway), CASH (kept by the provider, who must be named in {@code providerUserId}) or OFFLINE
     * (paid in cash to a staff member or agent and recorded by hand; {@code payerUserId} is who collected it). {@code channel} says
     * how a CASH sale reached the provider: CASH, or UPI paid to the provider's own UPI id (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md,
     * D13); it is passed through to the Wallet journal's metadata and changes nothing else.
     */
    public record Payment(@NotNull WalletPosting.SaleSource source, @Size(max = 64) String payerUserId,
                          @Pattern(regexp = InternalLedgerConstants.CHANNEL_PATTERN, message = InternalLedgerConstants.CHANNEL_MESSAGE)
                          String channel) {

        /** A payment without a collection channel. */
        public Payment(WalletPosting.SaleSource source, String payerUserId) {
            this(source, payerUserId, null);
        }
    }

    /**
     * A business event to share. {@code agentUserId}, {@code referrerUserId} and {@code providerUserId} (the driver, restaurant or
     * seller) are the people those shares are booked to; all are optional. No {@code franchiseId}: a company-run sale.
     * {@code gross} is {@code {code, value}} (its code is the currency the entries are booked in); a legacy bare number is read in the
     * deployment currency.
     */
    @JsonIgnoreProperties({"currency"}) // sent by callers not yet moved to stage 3; the amount carries its currency now
    public record PostingRequest(
            @NotBlank @Size(max = 64) String tenantId,
            @Size(max = 64) String franchiseId,
            @NotBlank @Size(max = 200) String eventId,
            @NotBlank @Size(max = 60) String eventType,
            @NotBlank @Size(max = 100) String vertical,
            @NotNull @PositiveMoney Money gross,
            @NotNull LocalDate occurredOn,
            @Size(max = 64) String agentUserId,
            @Size(max = 64) String referrerUserId,
            @Size(max = 64) String providerUserId,
            @Size(max = 20) String cityCode,
            @Valid Payment payment,
            @Size(max = 64) String customerUserId) {
    }

    /**
     * What the caller needs to know: whether anything was stored and how many entries, and what became of the wallet credit
     * ({@code wallet} is DISABLED, CREDITED, NOTHING_TO_CREDIT or ORGANIZATION_SALE for a sale without payment; SALE_BOOKED,
     * SALE_REVERSED or SALES_JOURNAL_DISABLED for one with payment, where only SALE_BOOKED means it was paid; {@code walletUnresolved} counts shares booked to a role, not a person).
     * {@code gst} is {@code {code, value}} in the sale's currency.
     */
    public record PostingResult(boolean duplicate, int entries, Money gst, String wallet, int walletCredited, int walletUnresolved) {
    }

    @Operation(summary = "Post a business event to the ledger",
            description = "Shares the gross amount by the commission plan in force on the day and stores one entry per non-zero share. Idempotent on the event id. With no franchiseId the sale is company-run: it is booked with no franchise under the organization's city, vertical or platform plan (400 when that plan shares to an owner or agent), and nothing is credited to wallets. 404 when the franchise or a plan for the vertical does not exist. "
                    + "The answer's wallet field says what happened: SALE_BOOKED (a paid sale was booked as one Wallet SALE journal), "
                    + "SALE_QUEUED (Wallet could not be reached: the sale is kept in the outbox and booked later; NOT booked yet, "
                    + "keep the sale unpaid and repeat the posting, which answers SALE_BOOKED once Wallet has it), "
                    + "SALE_REVERSED (that journal was reversed), ORGANIZATION_SALE, DISABLED, CREDITED or NOTHING_TO_CREDIT (a sale "
                    + "without payment), or SALES_JOURNAL_DISABLED: the request carried a payment but franchise.sales-journal.enabled is "
                    + "off here, so nothing was stored or booked and the caller must keep the sale unpaid and retry later. "
                    + "Only SALE_BOOKED means the payer was charged.")
    @PostMapping("/postings")
    public ResponseEntity<CommonResponseObject> post(@Valid @RequestBody PostingRequest request) {
        requireCompletePayment(request);
        if (request.payment() != null && !salesJournal) {
            // A paid sale is complete only once the Wallet journal debits the payer. With the journal off nothing would debit
            // anyone, so refuse explicitly (and store nothing): the caller keeps the sale unpaid and retries later.
            return ResponseEntity.ok(CommonResponseObject.success(new PostingResult(false, 0,
                    WebMoney.money(java.math.BigDecimal.ZERO, request.gross().code()),
                    InternalLedgerConstants.WALLET_SALES_JOURNAL_DISABLED, 0, 0)));
        }
        Map<CommissionParty, String> refs = new EnumMap<>(CommissionParty.class);
        String franchiseId = null;
        // the driver's own franchise (an active DRIVER member) wins over the pickup franchise the caller names (D9)
        String operator = postingFranchises == null ? request.franchiseId()
                : postingFranchises.franchiseOf(request.tenantId(), request.vertical(), request.franchiseId(), request.providerUserId());
        if (SaleOperatorType.of(operator) == SaleOperatorType.FRANCHISE) {
            var franchise = franchises.byId(request.tenantId(), operator.trim())
                    .orElseThrow(() -> FranchiseException.notFound("Franchise not found: " + operator));
            refs.put(CommissionParty.OWNER, franchise.ownerUserId());
            franchiseId = franchise.unitId();
        }
        putIfPresent(refs, CommissionParty.AGENT, request.agentUserId());
        putIfPresent(refs, CommissionParty.REFERRER, request.referrerUserId());
        putIfPresent(refs, CommissionParty.PROVIDER, request.providerUserId());
        completeParties(request, franchiseId, refs);
        Posting posting = ledger.post(new PostCommand(request.tenantId(), franchiseId, request.eventId(), request.eventType(),
                request.vertical(), request.gross().value(), request.gross().code(), request.occurredOn(), refs, 0, request.cityCode(), true));
        Money gst = WebMoney.money(posting.breakdown().gst(), request.gross().code());
        if (salesJournal && request.payment() != null) {
            // One Wallet journal with every party's share replaces the people-only credit below, so nothing is booked twice. A
            // repeat books nothing twice (the wallet keys it by the event id); a wallet that cannot be reached queues the sale.
            String channel = blankToNull(request.payment().channel());
            var outcome = channel == null
                    ? sales.book(request.tenantId(), request.eventId(), request.vertical(), request.eventType(),
                            request.payment().source(), blankToNull(request.payment().payerUserId()))
                    : sales.book(request.tenantId(), request.eventId(), request.vertical(), request.eventType(),
                            request.payment().source(), blankToNull(request.payment().payerUserId()), channel);
            CommissionSettlementUseCase.Status status = switch (outcome) {
                case BOOKED -> CommissionSettlementUseCase.Status.SALE_BOOKED;
                case REVERSED -> CommissionSettlementUseCase.Status.SALE_REVERSED;
                // Wallet is down: stored in the outbox, NOT booked yet; the caller keeps the sale unpaid and retries
                case QUEUED -> CommissionSettlementUseCase.Status.SALE_QUEUED;
            };
            return ResponseEntity.ok(CommonResponseObject.success(new PostingResult(posting.duplicate(), posting.entries().size(),
                    gst, status.name(), 0, 0)));
        }
        if (franchiseId == null) {
            return ResponseEntity.ok(CommonResponseObject.success(new PostingResult(posting.duplicate(), posting.entries().size(),
                    gst, CommissionSettlementUseCase.Status.ORGANIZATION_SALE.name(), 0, 0)));
        }
        // The ledger is idempotent, so a repeated call books nothing twice; the wallet credit is repeated every time, and the wallet
        // credits an event once. A wallet that cannot be reached fails this call, so the caller retries until both are done.
        var credit = settlement.settle(request.tenantId(), franchiseId, request.eventId(), request.vertical());
        return ResponseEntity.ok(CommonResponseObject.success(new PostingResult(posting.duplicate(), posting.entries().size(),
                gst, credit.status().name(), credit.credited(), credit.unresolved())));
    }

    /**
     * A refund of a posted sale: {@code eventId} is the sale's event id, {@code refundEventId} the refund's own (its idempotency key),
     * {@code amount} what the buyer got back ({@code {code, value}}, in the sale's currency), {@code vertical} the wallet app.
     */
    public record ReversalRequest(
            @NotBlank @Size(max = 64) String tenantId,
            @NotBlank @Size(max = 200) String eventId,
            @NotBlank @Size(max = 200) String refundEventId,
            @NotBlank @Size(max = 100) String vertical,
            @NotNull @PositiveMoney Money amount) {
    }

    /**
     * What the refund did: whether it was stored before, how many entries it has, what it gave back ({@code {code, value}}), and
     * {@code wallet}: SALE_REFUNDED (the Wallet SALE_REFUND journal is booked) or LEDGER_ONLY (the sale journal is switched off here).
     */
    public record ReversalResult(boolean duplicate, int entries, Money refunded, String wallet) {
    }

    @Operation(summary = "Give back part or all of a posted sale after a refund",
            description = "Shares the refund over the sale's ledger entries in proportion (platform, owner, agent, referrer and tax alike) and stores them under the refund's own event id, each naming the entry it undoes. With franchise.sales-journal on, the same parts are given back in Wallet as one SALE_REFUND journal. Idempotent on refundEventId. 404 when the sale has no entries; 400 when the refund is more than the sale has left; 409 SALE_REFUSED when a person already spent their share (the ledger keeps the refund; repeat the call later).")
    @PostMapping("/reversals")
    public ResponseEntity<CommonResponseObject> reverse(@Valid @RequestBody ReversalRequest request) {
        var reversal = ledger.reversePart(request.tenantId(), request.eventId(), request.refundEventId(), request.amount().value(),
                request.amount().code());
        java.math.BigDecimal refunded = reversal.entries().stream().map(e -> e.amount().negate())
                .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
        String wallet = InternalLedgerConstants.WALLET_LEDGER_ONLY;
        if (salesJournal) {
            sales.refund(request.tenantId(), request.eventId(), request.refundEventId(), request.vertical());
            wallet = InternalLedgerConstants.WALLET_SALE_REFUNDED;
        }
        return ResponseEntity.ok(CommonResponseObject.success(new ReversalResult(reversal.duplicate(), reversal.entries().size(),
                WebMoney.money(refunded, request.amount().code()), wallet)));
    }

    /** A wallet sale names its payer and a cash sale its provider, so the wallet knows who pays and who kept the cash. */
    private static void requireCompletePayment(PostingRequest request) {
        Payment payment = request.payment();
        if (payment == null) {
            return;
        }
        if (payment.source() == WalletPosting.SaleSource.OFFLINE && blankToNull(payment.payerUserId()) == null) {
            throw FranchiseException.invalid("A sale paid in cash to an agent must name who collected it (payerUserId)");
        }
        if (payment.source() == WalletPosting.SaleSource.WALLET && blankToNull(payment.payerUserId()) == null) {
            throw FranchiseException.invalid("A sale paid from a wallet must name its payer");
        }
        if (payment.source() == WalletPosting.SaleSource.EARNINGS && blankToNull(payment.payerUserId()) == null) {
            throw FranchiseException.invalid("A sale paid from earnings must name the driver who pays (payerUserId)");
        }
        if (payment.source() == WalletPosting.SaleSource.CASH && blankToNull(request.providerUserId()) == null) {
            throw FranchiseException.invalid("A cash sale must name the provider who kept the cash");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /**
     * Event type catalog and customer attribution (docs/FRANCHISE_PLAN.md, steps 5 and 6): refuses an event type the catalog does not
     * know, and fills the AGENT and REFERRER the caller did not name from the customer's attribution (caller-supplied ids win).
     */
    private void completeParties(PostingRequest request, String franchiseId, Map<CommissionParty, String> refs) {
        if (parties != null) {
            parties.complete(new PostingPartiesUseCase.Sale(request.tenantId(), request.vertical(), request.eventType(), franchiseId,
                    request.customerUserId()), refs);
        }
    }

    private static void putIfPresent(Map<CommissionParty, String> refs, CommissionParty party, String userId) {
        if (userId != null && !userId.isBlank()) {
            refs.put(party, userId.trim());
        }
    }
}
