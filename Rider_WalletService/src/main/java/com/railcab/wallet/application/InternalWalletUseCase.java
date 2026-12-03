package com.railcab.wallet.application;

import java.math.BigDecimal;
import com.railcab.wallet.application.view.AgentLinkView;
import com.railcab.wallet.application.view.HoldView;
import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.AgentLink;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.LinkSource;
import com.railcab.wallet.domain.model.LinkStatus;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.port.AgentLinkRepository;
import com.railcab.wallet.domain.port.HoldRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Calls from app backends (service token only, {@code /api/v1/wallet/internal/**}): consume, holds, refunds,
 * grants, purchases, agent links and activation commission. Every value-moving call carries an Idempotency-Key; a retry
 * returns the original journal with {@code replayed=true}.
 */
@Service
public class InternalWalletUseCase {

    private final PostingService posting;
    private final HoldRepository holds;
    private final AgentLinkRepository links;
    private final AppPolicy appPolicy;
    private final IdempotencyService idempotency;
    private final WalletSettings settings;
    private final Clock clock;
    private final TransactionTemplate tx;

    public InternalWalletUseCase(PostingService posting, HoldRepository holds, AgentLinkRepository links,
                                 AppPolicy appPolicy, IdempotencyService idempotency, WalletSettings settings,
                                 Clock clock, PlatformTransactionManager transactionManager) {
        this.posting = posting;
        this.holds = holds;
        this.links = links;
        this.appPolicy = appPolicy;
        this.idempotency = idempotency;
        this.settings = settings;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
    }

    /** CONSUME. */
    public JournalView consume(CallerIdentity service, String idempotencyKey, String correlationId,
                               WalletCommands.Consume command) {
        String key = idempotency.requireKey(idempotencyKey);
        String userId = Inputs.required(command.userId(), "userId");
        String appCode = Inputs.required(command.appCode(), "appCode");
        String referenceType = Inputs.required(command.referenceType(), "referenceType");
        String referenceId = Inputs.required(command.referenceId(), "referenceId");
        Money amount = Inputs.positiveAmount(command.amount());
        CommandContext ctx = CommandContext.of(service, key, idempotency.hash(JournalType.CONSUME, userId, appCode,
                amount, referenceType, referenceId, command.description()), correlationId);
        var replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        requireConsumeLimit(amount);
        appPolicy.requireConsumer(appCode);
        return posting.consume(ctx, userId, appCode, amount, referenceType, referenceId, command.description());
    }

    /** RIDE_SETTLEMENT: the fare leaves the payer's wallet in one journal, split between the payee and the platform. */
    public JournalView settleRide(CallerIdentity service, String idempotencyKey, String correlationId,
                                  WalletCommands.RideSettlement command) {
        String key = idempotency.requireKey(idempotencyKey);
        String payer = Inputs.required(command.payerUserId(), "payerUserId");
        String payee = Inputs.required(command.payeeUserId(), "payeeUserId");
        String appCode = Inputs.required(command.appCode(), "appCode");
        String referenceType = Inputs.required(command.referenceType(), "referenceType");
        String referenceId = Inputs.required(command.referenceId(), "referenceId");
        Money amount = Inputs.positiveAmount(command.amount());
        Money platformFee = Inputs.amount(command.platformFee(), "platformFee");
        if (payer.equals(payee)) {
            throw Inputs.invalid("The payer and the payee must be different people");
        }
        if (!amount.greaterThan(platformFee)) {
            throw Inputs.invalid("platformFee must be less than amount");
        }
        CommandContext ctx = CommandContext.of(service, key, idempotency.hash(JournalType.RIDE_SETTLEMENT, payer, payee,
                appCode, amount, platformFee, referenceType, referenceId, command.description(),
                command.payeeToEarnings() ? WalletApplicationConstants.EARNINGS_FINGERPRINT : ""), correlationId);
        var replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        requireConsumeLimit(amount);
        appPolicy.requireConsumer(appCode);
        if (command.payeeToEarnings()) {
            return posting.settleRideToEarnings(ctx, payer, payee, appCode, amount, platformFee, referenceType, referenceId,
                    command.description());
        }
        return posting.settleRide(ctx, payer, payee, appCode, amount, platformFee, referenceType, referenceId,
                command.description());
    }

    /** HOLD. */
    public HoldView openHold(CallerIdentity service, String idempotencyKey, String correlationId,
                             WalletCommands.OpenHold command) {
        String key = idempotency.requireKey(idempotencyKey);
        String userId = Inputs.required(command.userId(), "userId");
        String appCode = Inputs.required(command.appCode(), "appCode");
        String referenceType = Inputs.required(command.referenceType(), "referenceType");
        String referenceId = Inputs.required(command.referenceId(), "referenceId");
        Money amount = Inputs.positiveAmount(command.amount());
        Duration ttl = holdTtl(command.ttlSeconds());
        CommandContext ctx = CommandContext.of(service, key, idempotency.hash(JournalType.HOLD, userId, appCode, amount,
                referenceType, referenceId, command.ttlSeconds()), correlationId);
        var replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return holdOf(replay.get());
        }
        requireConsumeLimit(amount);
        appPolicy.requireConsumer(appCode);
        return holdOf(posting.openHold(ctx, userId, appCode, amount, referenceType, referenceId, ttl));
    }

    /** HOLD_CAPTURE (amount at most the held amount; the rest goes back to the wallet). */
    public HoldView capture(CallerIdentity service, String idempotencyKey, String correlationId, String holdId,
                            BigDecimal captured) {
        String key = idempotency.requireKey(idempotencyKey);
        UUID id = Inputs.pathId(holdId, "Hold");
        Money amount = Inputs.positiveAmount(captured);
        CommandContext ctx = CommandContext.of(service, key,
                idempotency.hash(JournalType.HOLD_CAPTURE, id, amount), correlationId);
        var replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return holdOf(replay.get());
        }
        return holdOf(posting.captureHold(ctx, id, amount));
    }

    /** HOLD_RELEASE. */
    public HoldView release(CallerIdentity service, String idempotencyKey, String correlationId, String holdId) {
        String key = idempotency.requireKey(idempotencyKey);
        UUID id = Inputs.pathId(holdId, "Hold");
        CommandContext ctx = CommandContext.of(service, key, idempotency.hash(JournalType.HOLD_RELEASE, id),
                correlationId);
        var replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return holdOf(replay.get());
        }
        return holdOf(posting.releaseHold(ctx, id));
    }

    /** REFUND of a CONSUME or HOLD_CAPTURE. */
    public JournalView refund(CallerIdentity service, String idempotencyKey, String correlationId,
                              WalletCommands.Refund command) {
        String key = idempotency.requireKey(idempotencyKey);
        UUID original = Inputs.uuid(command.originalJournalId(), "originalJournalId");
        String reason = Inputs.required(command.reason(), "reason");
        Money amount = Inputs.positiveAmount(command.amount());
        CommandContext ctx = CommandContext.of(service, key,
                idempotency.hash(JournalType.REFUND, original, amount, reason), correlationId);
        var replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        return posting.refund(ctx, original, amount, reason);
    }

    /** PURCHASE (refused with PURCHASE_DISABLED unless purchases are switched on). */
    public JournalView purchase(CallerIdentity service, String idempotencyKey, String correlationId,
                                WalletCommands.Purchase command) {
        if (!settings.purchaseEnabled()) {
            throw new WalletDomainException(WalletErrorCode.PURCHASE_DISABLED, "Buying credits is not enabled");
        }
        String key = idempotency.requireKey(idempotencyKey);
        String userId = Inputs.required(command.userId(), "userId");
        String appCode = Inputs.required(command.appCode(), "appCode");
        String paymentId = Inputs.required(command.paymentId(), "paymentId");
        Money amount = Inputs.positiveAmount(command.amount());
        CommandContext ctx = CommandContext.of(service, key,
                idempotency.hash(JournalType.PURCHASE, userId, appCode, amount, paymentId), correlationId);
        var replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        appPolicy.requireIssuer(appCode);
        return posting.purchase(ctx, userId, appCode, amount, paymentId);
    }

    /**
     * Grant from an app backend (rewards, promotions): an ADMIN_GRANT journal initiated by SERVICE carrying the
     * caller's reference. The app must be enabled and allowed to issue credits.
     */
    public JournalView grant(CallerIdentity service, String idempotencyKey, String correlationId,
                             WalletCommands.ServiceGrant command) {
        String key = idempotency.requireKey(idempotencyKey);
        String userId = Inputs.required(command.userId(), "userId");
        String appCode = Inputs.required(command.appCode(), "appCode");
        String reason = Inputs.required(command.reason(), "reason");
        String referenceType = Inputs.required(command.referenceType(), "referenceType");
        String referenceId = Inputs.required(command.referenceId(), "referenceId");
        Money amount = Inputs.positiveAmount(command.amount());
        CommandContext ctx = CommandContext.of(service, key, idempotency.hash(JournalType.ADMIN_GRANT, userId, appCode,
                amount, reason, referenceType, referenceId), correlationId);
        var replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        appPolicy.requireIssuer(appCode);
        return posting.grant(ctx, userId, appCode, amount, reason, referenceType, referenceId);
    }

    /**
     * OPENING_BALANCE: another system carries a user's balance over. The app must be enabled (it need not be allowed to
     * issue: nothing is issued, the money was already owed). Idempotent on the key; one per user and app.
     */
    public JournalView openingBalance(CallerIdentity service, String idempotencyKey, String correlationId,
                                      WalletCommands.OpeningBalance command) {
        String key = idempotency.requireKey(idempotencyKey);
        String userId = Inputs.required(command.userId(), "userId");
        String appCode = Inputs.required(command.appCode(), "appCode");
        String sourceSystem = Inputs.required(command.sourceSystem(), "sourceSystem");
        String sourceRef = Inputs.required(command.sourceRef(), "sourceRef");
        Money amount = Inputs.positiveAmount(command.amount());
        CommandContext ctx = CommandContext.of(service, key, idempotency.hash(JournalType.OPENING_BALANCE, userId,
                appCode, amount, sourceSystem, sourceRef), correlationId);
        var replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        appPolicy.requireEnabled(appCode);
        return posting.openingBalance(ctx, userId, appCode, amount, sourceSystem, sourceRef);
    }

    /**
     * REFUND_CREDIT: a refund of a payment taken outside the wallet is credited to the wallet. Not gated by the
     * purchase switch (it returns money the customer already paid). The app must be enabled. Idempotent on the key.
     */
    public JournalView refundCredit(CallerIdentity service, String idempotencyKey, String correlationId,
                                    WalletCommands.RefundCredit command) {
        String key = idempotency.requireKey(idempotencyKey);
        String userId = Inputs.required(command.userId(), "userId");
        String appCode = Inputs.required(command.appCode(), "appCode");
        String paymentId = Inputs.required(command.paymentId(), "paymentId");
        String refundId = Inputs.required(command.refundId(), "refundId");
        Money amount = Inputs.positiveAmount(command.amount());
        CommandContext ctx = CommandContext.of(service, key, idempotency.hash(JournalType.REFUND_CREDIT, userId,
                appCode, amount, paymentId, refundId), correlationId);
        var replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        appPolicy.requireEnabled(appCode);
        return posting.refundCredit(ctx, userId, appCode, amount, paymentId, refundId);
    }

    /**
     * FRANCHISE_AGENT_ALLOCATION: an agent's share of their franchise's wallet allocation, credited to their central wallet when
     * they join. Idempotent on the key; the membership id is also the journal's reference, so one membership is never credited
     * twice under another key. Not gated by the purchase switch and needs no canIssue; the app must be enabled.
     */
    public JournalView franchiseAgentAllocation(CallerIdentity service, String idempotencyKey, String correlationId,
                                                WalletCommands.FranchiseAgentAllocation command) {
        String key = idempotency.requireKey(idempotencyKey);
        String userId = Inputs.required(command.userId(), "userId");
        String appCode = Inputs.required(command.appCode(), "appCode");
        String franchiseId = Inputs.required(command.franchiseId(), "franchiseId");
        String memberId = Inputs.required(command.memberId(), "memberId");
        Money amount = Inputs.positiveAmount(command.amount());
        CommandContext ctx = CommandContext.of(service, key, idempotency.hash(JournalType.FRANCHISE_AGENT_ALLOCATION, userId,
                appCode, amount, franchiseId, memberId), correlationId);
        var replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        appPolicy.requireEnabled(appCode);
        return posting.franchiseAgentAllocation(ctx, userId, appCode, amount, franchiseId, memberId);
    }

    /** Most recipients one franchise event may be shared between. */
    private static final int MAX_FRANCHISE_SHARES = 20;

    /**
     * FRANCHISE_COMMISSION: the shares of one franchise event credited together. Recipients named twice are summed into one
     * credit. Idempotent on the key; the event id is also the journal's reference, so an event is never credited twice under
     * another key. Not gated by the purchase switch (it pays out earnings); the app must be enabled.
     */
    public JournalView franchiseCommission(CallerIdentity service, String idempotencyKey, String correlationId,
                                           WalletCommands.FranchiseCommission command) {
        String key = idempotency.requireKey(idempotencyKey);
        String appCode = Inputs.required(command.appCode(), "appCode");
        String franchiseId = Inputs.required(command.franchiseId(), "franchiseId");
        String eventId = Inputs.required(command.eventId(), "eventId");
        var shares = command.shares();
        if (shares == null || shares.isEmpty() || shares.size() > MAX_FRANCHISE_SHARES) {
            throw Inputs.invalid("shares must have between 1 and " + MAX_FRANCHISE_SHARES + " entries");
        }
        java.util.Map<String, Money> byUser = new java.util.TreeMap<>();
        StringBuilder fingerprint = new StringBuilder();
        for (WalletCommands.FranchiseShare share : shares) {
            String userId = Inputs.required(share.userId(), "userId");
            Money amount = Inputs.positiveAmount(share.amount());
            byUser.merge(userId, amount, Money::plus);
            fingerprint.append(userId).append(':').append(share.party()).append(':').append(amount).append(';');
        }
        CommandContext ctx = CommandContext.of(service, key, idempotency.hash(JournalType.FRANCHISE_COMMISSION, appCode,
                franchiseId, eventId, fingerprint.toString()), correlationId);
        var replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        appPolicy.requireEnabled(appCode);
        return posting.franchiseCommission(ctx, appCode, franchiseId, eventId, byUser, shares);
    }

    /** OFFLINE_COLLECTION: a staff member records offline money (cash, UPI, bank transfer) they collected. */
    public JournalView recordOfflineCollection(CallerIdentity service, String idempotencyKey, String correlationId,
                                               WalletCommands.OfflineCash command) {
        return offlineCash(JournalType.OFFLINE_COLLECTION, service, idempotencyKey, correlationId, command);
    }

    /** OFFLINE_SETTLEMENT: the organization confirms the collected money was received. */
    public JournalView settleOfflineCollection(CallerIdentity service, String idempotencyKey, String correlationId,
                                               WalletCommands.OfflineCash command) {
        return offlineCash(JournalType.OFFLINE_SETTLEMENT, service, idempotencyKey, correlationId, command);
    }

    private JournalView offlineCash(JournalType type, CallerIdentity service, String idempotencyKey,
                                    String correlationId, WalletCommands.OfflineCash command) {
        String key = idempotency.requireKey(idempotencyKey);
        String collector = Inputs.required(command.collectorUserId(), "collectorUserId");
        String appCode = Inputs.required(command.appCode(), "appCode");
        String referenceType = Inputs.required(command.referenceType(), "referenceType");
        String referenceId = Inputs.required(command.referenceId(), "referenceId");
        Money amount = Inputs.positiveAmount(command.amount());
        CommandContext ctx = CommandContext.of(service, key, idempotency.hash(type, collector, appCode, amount,
                referenceType, referenceId, command.note()), correlationId);
        var replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        appPolicy.requireEnabled(appCode);
        return type == JournalType.OFFLINE_COLLECTION
                ? posting.offlineCollection(ctx, collector, appCode, amount, referenceType, referenceId, command.note())
                : posting.offlineSettlement(ctx, collector, appCode, amount, referenceType, referenceId, command.note());
    }

    /**
     * Kept for app backends that still report a customer's agent; the wallet no longer creates agent links (it holds no
     * commission logic: the franchise service owns agent attribution and commission). The call validates its input and
     * answers the customer's existing ACTIVE link, or, when there is none, the requested link as a not-stored ENDED
     * placeholder.
     */
    public AgentLinkView linkCustomer(CallerIdentity service, WalletCommands.LinkCustomer command) {
        String customer = Inputs.required(command.customerUserId(), "customerUserId");
        String agent = Inputs.required(command.agentUserId(), "agentUserId");
        String appCode = Inputs.required(command.appCode(), "appCode");
        LinkSource source = Inputs.requiredEnum(LinkSource.class, command.source(), "source");
        if (customer.equals(agent)) {
            throw Inputs.invalid("A customer can not be linked to themselves");
        }
        appPolicy.requireEnabled(appCode);
        Instant now = clock.instant();
        return links.findActive(service.tenantId(), customer).map(AgentLinkView::of)
                .orElseGet(() -> AgentLinkView.of(new AgentLink(UUID.randomUUID(), service.tenantId(), customer, agent,
                        appCode, source, LinkStatus.ENDED, now, now, null)));
    }

    /**
     * Kept for app backends that still report a customer activation; the wallet pays no commission of its own, so after
     * validating the input this always answers null (no journal). Activation commission belongs to the franchise service.
     */
    public JournalView activation(CallerIdentity service, String idempotencyKey, String correlationId,
                                  WalletCommands.Activation command) {
        idempotency.requireKey(idempotencyKey);
        Inputs.required(command.customerUserId(), "customerUserId");
        String appCode = Inputs.required(command.appCode(), "appCode");
        Inputs.required(command.referenceId(), "referenceId");
        appPolicy.requireEnabled(appCode);
        return null;
    }

    private void requireConsumeLimit(Money amount) {
        if (amount.greaterThan(settings.maxPerConsume())) {
            throw new WalletDomainException(WalletErrorCode.LIMIT_EXCEEDED,
                    "A single consume may not exceed " + settings.maxPerConsume() + " credits");
        }
    }

    private Duration holdTtl(Integer ttlSeconds) {
        if (ttlSeconds == null) {
            return settings.defaultHoldTtl();
        }
        if (ttlSeconds <= 0) {
            throw Inputs.invalid("ttlSeconds must be positive");
        }
        Duration ttl = Duration.ofSeconds(ttlSeconds);
        if (ttl.compareTo(settings.maxHoldTtl()) > 0) {
            throw Inputs.invalid("ttlSeconds may be at most " + settings.maxHoldTtl().toSeconds());
        }
        return ttl;
    }

    private HoldView holdOf(JournalView journal) {
        return holds.findByJournal(UUID.fromString(journal.journalId())).map(HoldView::of)
                .orElseThrow(() -> new IllegalStateException("No hold for journal " + journal.journalId()));
    }
}
