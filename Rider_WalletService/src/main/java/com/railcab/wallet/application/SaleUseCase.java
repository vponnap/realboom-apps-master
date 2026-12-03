package com.railcab.wallet.application;

import java.math.BigDecimal;
import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.Money;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Books one sale of any request type with every party's share as one SALE journal (docs/OPERATING_MODEL_DESIGN.md, section 6).
 * Called with the service token by Rider_FranchiseService, which knows the plan and the people; idempotent on the caller's key
 * (use {@code sale:<eventId>}) and, as a last line of defence, booked once per event id.
 */
@Service
public class SaleUseCase {

    private final PostingService posting;
    private final AppPolicy appPolicy;
    private final IdempotencyService idempotency;
    private final SettlementSettings settlement;

    /** A use case whose gateway and cash sales wait for their money (the defaults). */
    public SaleUseCase(PostingService posting, AppPolicy appPolicy, IdempotencyService idempotency) {
        this(posting, appPolicy, idempotency, SettlementSettings.defaults());
    }

    @org.springframework.beans.factory.annotation.Autowired
    public SaleUseCase(PostingService posting, AppPolicy appPolicy, IdempotencyService idempotency, SettlementSettings settlement) {
        this.posting = posting;
        this.appPolicy = appPolicy;
        this.idempotency = idempotency;
        this.settlement = settlement;
    }

    public JournalView sale(CallerIdentity service, String idempotencyKey, String correlationId, WalletCommands.Sale command) {
        String key = idempotency.requireKey(idempotencyKey);
        String appCode = Inputs.required(command.appCode(), "appCode");
        String requestType = Inputs.required(command.requestType(), "requestType");
        String eventId = Inputs.required(command.eventId(), "eventId");
        Money gross = Inputs.positiveAmount(command.gross());
        WalletCommands.SaleSource source = command.source();
        if (source == null) {
            throw Inputs.invalid("source must be WALLET, GATEWAY, CASH, OFFLINE or EARNINGS");
        }
        if (source == WalletCommands.SaleSource.WALLET || source == WalletCommands.SaleSource.OFFLINE
                || source == WalletCommands.SaleSource.EARNINGS) {
            // a wallet sale names its payer, an offline one who collected the cash, an earnings one the driver who pays
            Inputs.required(command.payerUserId(), "payerUserId");
        }
        List<WalletCommands.SaleShare> shares = command.shares();
        if (shares == null || shares.isEmpty() || shares.size() > WalletApplicationConstants.MAX_SALE_SHARES) {
            throw Inputs.invalid("shares must have between 1 and " + WalletApplicationConstants.MAX_SALE_SHARES + " entries");
        }
        List<PostingService.SaleLine> lines = new ArrayList<>();
        StringBuilder fingerprint = new StringBuilder();
        for (WalletCommands.SaleShare share : shares) {
            PostingService.SaleLine line = SaleShares.line(share);
            lines.add(line);
            fingerprint(fingerprint, line);
        }
        Money total = lines.stream().map(PostingService.SaleLine::amount).reduce(Money.ZERO, Money::plus);
        if (!total.equals(gross)) {
            throw Inputs.invalid("The shares add up to " + total + ", not to the gross " + gross);
        }
        if (source == WalletCommands.SaleSource.CASH && lines.stream()
                .noneMatch(l -> l.partyType() == WalletCommands.SharePartyType.PROVIDER && l.userId() != null)) {
            throw Inputs.invalid("A cash sale must name the provider who kept the cash in its PROVIDER share");
        }
        String eventType = command.eventType() == null || command.eventType().isBlank() ? null : command.eventType().trim();
        // the v1 hash stays as it was, so a v1 retry after this release still replays a sale booked before it
        CommandContext ctx = CommandContext.of(service, key, eventType == null
                ? idempotency.hash(JournalType.SALE, appCode, requestType, eventId, gross, source, command.payerUserId(), fingerprint.toString())
                : idempotency.hash(JournalType.SALE, appCode, requestType, eventId, gross, source, command.payerUserId(), fingerprint.toString(),
                eventType), correlationId);
        var replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        appPolicy.requireEnabled(appCode);
        // the channel is metadata only and stays out of the request hash, so a retry with or without it replays the same sale
        String channel = command.channel() == null || command.channel().isBlank() ? null : command.channel().trim();
        WalletCommands.Sale normalized = new WalletCommands.Sale(appCode, requestType, eventId, command.gross(), source,
                command.payerUserId(), shares, eventType, channel);
        return posting.sale(ctx, normalized, gross, lines, settlement.pending(source));
    }

    /**
     * Settles a PENDING sale once its money arrived (Payment captured the gateway payment; the provider handed the cash over):
     * its parked earnings move to the payable accounts in one SALE_SETTLEMENT journal. Idempotent on the key (use
     * {@code sale-settle:<eventId>}) and on the sale: settling a settled sale answers the settlement again.
     */
    public JournalView settle(CallerIdentity service, String idempotencyKey, String correlationId, String eventId) {
        String key = idempotency.requireKey(idempotencyKey);
        String event = Inputs.required(eventId, "eventId");
        CommandContext ctx = CommandContext.of(service, key, idempotency.hash(JournalType.SALE_SETTLEMENT, event), correlationId);
        var replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        return posting.settleSale(ctx, event);
    }

    /**
     * Cancels a PENDING sale whose money will never arrive: the sale is reversed whole and its settlement CANCELLED. Idempotent on
     * the key (use {@code sale-cancel:<eventId>}) and on the sale. A settled sale is refused (SALE_NOT_PENDING): refund it instead.
     */
    public JournalView cancel(CallerIdentity service, String idempotencyKey, String correlationId, String eventId, String reason) {
        String key = idempotency.requireKey(idempotencyKey);
        String event = Inputs.required(eventId, "eventId");
        String why = Inputs.required(reason, "reason");
        CommandContext ctx = CommandContext.of(service, key, idempotency.hash(JournalType.REVERSAL, event, why), correlationId);
        var replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        return posting.cancelSale(ctx, event, why);
    }

    /** Appends one share to the request fingerprint; a v1 share keeps the exact text it always had. */
    private static void fingerprint(StringBuilder out, PostingService.SaleLine line) {
        out.append(line.party()).append(':').append(line.userId()).append(':').append(line.amount());
        if (line.partyType() != SaleShares.legacyType(line.party())) {
            out.append(':').append(line.partyType());
        }
        out.append(';');
    }

    /**
     * SALE_REFUND: all or part of a booked sale given back after a refund. Idempotent on the caller's key (use
     * {@code sale-refund:<refundEventId>}); the parts must add up to the amount.
     */
    public JournalView saleRefund(CallerIdentity service, String idempotencyKey, String correlationId, WalletCommands.SaleRefund command) {
        String key = idempotency.requireKey(idempotencyKey);
        String appCode = Inputs.required(command.appCode(), "appCode");
        String saleEventId = Inputs.required(command.saleEventId(), "saleEventId");
        String refundEventId = Inputs.required(command.refundEventId(), "refundEventId");
        Money amount = Inputs.positiveAmount(command.amount());
        List<WalletCommands.SaleShare> shares = command.shares();
        if (shares == null || shares.isEmpty() || shares.size() > WalletApplicationConstants.MAX_SALE_SHARES) {
            throw Inputs.invalid("shares must have between 1 and " + WalletApplicationConstants.MAX_SALE_SHARES + " entries");
        }
        List<PostingService.SaleLine> lines = new ArrayList<>();
        StringBuilder fingerprint = new StringBuilder();
        for (WalletCommands.SaleShare share : shares) {
            PostingService.SaleLine line = SaleShares.line(share);
            lines.add(line);
            fingerprint(fingerprint, line);
        }
        Money total = lines.stream().map(PostingService.SaleLine::amount).reduce(Money.ZERO, Money::plus);
        if (!total.equals(amount)) {
            throw Inputs.invalid("The shares add up to " + total + ", not to the amount " + amount);
        }
        CommandContext ctx = CommandContext.of(service, key, idempotency.hash(JournalType.SALE_REFUND, appCode, saleEventId, refundEventId,
                amount, fingerprint.toString()), correlationId);
        var replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        appPolicy.requireEnabled(appCode);
        return posting.saleRefund(ctx, command, amount, lines);
    }

    /** OFFLINE_SALE_HANDOVER: an agent hands the cash collected for sales to the organization. */
    public JournalView offlineHandover(CallerIdentity service, String idempotencyKey, String correlationId, String collectorUserId,
                                       String appCode, BigDecimal amount, String reference, String note) {
        String key = idempotency.requireKey(idempotencyKey);
        String collector = Inputs.required(collectorUserId, "collectorUserId");
        String app = Inputs.required(appCode, "appCode");
        String ref = Inputs.required(reference, "reference");
        Money money = Inputs.positiveAmount(amount);
        CommandContext ctx = CommandContext.of(service, key, idempotency.hash(JournalType.OFFLINE_SALE_HANDOVER, collector, app, money, ref,
                note), correlationId);
        var replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        appPolicy.requireEnabled(app);
        return posting.offlineSaleHandover(ctx, collector, app, money, ref, note);
    }
}
