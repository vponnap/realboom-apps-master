package com.railcab.wallet.application;

import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Direction;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.port.UserDirectory;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

/**
 * Admin journals: grants, agent float top-ups, adjustments and reversals. Each carries the admin's reason and the
 * target balance before/after in its metadata (domain audit). Who may call them is decided by the gateway's
 * privilege check; this service only requires an authenticated staff caller.
 */
@Service
public class AdminLedgerUseCase {

    private final PostingService posting;
    private final UserDirectory directory;
    private final AppPolicy appPolicy;
    private final IdempotencyService idempotency;
    private final ApprovalPolicy approvals;

    private final PeriodGuard periods;
    private final TreasuryGuard treasury;

    @org.springframework.beans.factory.annotation.Autowired
    public AdminLedgerUseCase(PostingService posting, UserDirectory directory, AppPolicy appPolicy,
                              IdempotencyService idempotency, ApprovalPolicy approvals, PeriodGuard periods, TreasuryGuard treasury) {
        this.posting = posting;
        this.directory = directory;
        this.appPolicy = appPolicy;
        this.idempotency = idempotency;
        this.approvals = approvals;
        this.periods = periods;
        this.treasury = treasury;
    }

    public AdminLedgerUseCase(PostingService posting, UserDirectory directory, AppPolicy appPolicy,
                              IdempotencyService idempotency, ApprovalPolicy approvals, PeriodGuard periods) {
        this(posting, directory, appPolicy, idempotency, approvals, periods, TreasuryGuard.none());
    }

    public AdminLedgerUseCase(PostingService posting, UserDirectory directory, AppPolicy appPolicy,
                              IdempotencyService idempotency, ApprovalPolicy approvals) {
        this(posting, directory, appPolicy, idempotency, approvals, PeriodGuard.none());
    }

    /** Without a threshold: nothing ever needs approval. */
    public AdminLedgerUseCase(PostingService posting, UserDirectory directory, AppPolicy appPolicy, IdempotencyService idempotency) {
        this(posting, directory, appPolicy, idempotency, ApprovalPolicy.disabled());
    }

    /** Grants credits to a customer (ADMIN_GRANT). The customer must exist in UAM. */
    public JournalView grant(CallerIdentity admin, String idempotencyKey, String correlationId,
                             WalletCommands.Grant command) {
        return grant(admin, idempotencyKey, correlationId, command, false);
    }

    /** As {@link #grant}; {@code approved} is true when a second person already approved it, so the threshold does not apply. */
    JournalView grant(CallerIdentity admin, String idempotencyKey, String correlationId, WalletCommands.Grant command, boolean approved) {
        String key = idempotency.requireKey(idempotencyKey);
        String userId = Inputs.required(command.userId(), "userId");
        String appCode = Inputs.required(command.appCode(), "appCode");
        String reason = Inputs.required(command.reason(), "reason");
        Money amount = Inputs.positiveAmount(command.amount());
        CommandContext ctx = CommandContext.of(admin, key,
                idempotency.hash(JournalType.ADMIN_GRANT, userId, amount, appCode, reason), correlationId);
        Optional<JournalView> replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        if (!approved) {
            approvals.requireDirectAllowed(amount);
        }
        appPolicy.requireIssuer(appCode);
        if (!directory.exists(userId)) {
            throw new WalletDomainException(WalletErrorCode.CUSTOMER_NOT_FOUND, "Customer not found");
        }
        OrganizationPeople.requireMember(directory, admin.tenantId(), userId);
        return treasury.issuing(admin.tenantId(), appCode, amount, admin.userId(), key, () -> posting.grant(ctx, userId, appCode, amount, reason));
    }

    /**
     * Confirms that cash a staff member had collected has reached the organization (OFFLINE_SETTLEMENT). The staff
     * member's cash in hand goes down and "cash received" goes up; a staff member can never hand over more than they hold.
     */
    public JournalView settleCash(CallerIdentity admin, String idempotencyKey, String correlationId, WalletCommands.SettleCash command) {
        String key = idempotency.requireKey(idempotencyKey);
        String collector = Inputs.required(command.collectorUserId(), "collectorUserId");
        String appCode = Inputs.required(command.appCode(), "appCode");
        Money amount = Inputs.positiveAmount(command.amount());
        String note = command.note() == null || command.note().isBlank() ? null : command.note().trim();
        CommandContext ctx = CommandContext.of(admin, key,
                idempotency.hash(JournalType.OFFLINE_SETTLEMENT, collector, appCode, amount, note), correlationId);
        Optional<JournalView> replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        appPolicy.requireEnabled(appCode);
        return posting.offlineSettlement(ctx, collector, appCode, amount, WalletApplicationConstants.REFERENCE_CASH_HANDOVER, key, note);
    }

    /** Removes cash a staff member held from their books as a loss (WRITE_OFF). Final: it cannot be reversed. */
    public JournalView writeOff(CallerIdentity admin, String idempotencyKey, String correlationId, WalletCommands.WriteOff command) {
        String key = idempotency.requireKey(idempotencyKey);
        String collector = Inputs.required(command.collectorUserId(), "collectorUserId");
        String appCode = Inputs.required(command.appCode(), "appCode");
        Money amount = Inputs.positiveAmount(command.amount());
        String note = Inputs.required(command.note(), "note");
        CommandContext ctx = CommandContext.of(admin, key,
                idempotency.hash(JournalType.WRITE_OFF, collector, appCode, amount, note), correlationId);
        Optional<JournalView> replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        appPolicy.requireEnabled(appCode);
        return posting.writeOff(ctx, collector, appCode, amount, WalletApplicationConstants.REFERENCE_DISPUTE, key, note);
    }

    /** Gives an agent float (AGENT_FLOAT_TOPUP). The agent must exist in UAM. */
    public JournalView floatTopUp(CallerIdentity admin, String idempotencyKey, String correlationId,
                                  WalletCommands.FloatTopUp command) {
        return floatTopUp(admin, idempotencyKey, correlationId, command, false);
    }

    JournalView floatTopUp(CallerIdentity admin, String idempotencyKey, String correlationId, WalletCommands.FloatTopUp command, boolean approved) {
        String key = idempotency.requireKey(idempotencyKey);
        String agentUserId = Inputs.required(command.agentUserId(), "agentUserId");
        String appCode = Inputs.required(command.appCode(), "appCode");
        String reason = Inputs.required(command.reason(), "reason");
        Money amount = Inputs.positiveAmount(command.amount());
        CommandContext ctx = CommandContext.of(admin, key,
                idempotency.hash(JournalType.AGENT_FLOAT_TOPUP, agentUserId, amount, appCode, reason), correlationId);
        Optional<JournalView> replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        if (!approved) {
            approvals.requireDirectAllowed(amount);
        }
        appPolicy.requireIssuer(appCode);
        if (!directory.exists(agentUserId)) {
            throw new WalletDomainException(WalletErrorCode.NOT_FOUND, "Agent not found");
        }
        OrganizationPeople.requireMember(directory, admin.tenantId(), agentUserId);
        return posting.floatTopUp(ctx, agentUserId, appCode, amount, reason);
    }

    /** Manual correction of a customer wallet, agent float or agent earnings (ADJUSTMENT). */
    public JournalView adjust(CallerIdentity admin, String idempotencyKey, String correlationId,
                              WalletCommands.Adjustment command) {
        return adjust(admin, idempotencyKey, correlationId, command, false);
    }

    JournalView adjust(CallerIdentity admin, String idempotencyKey, String correlationId, WalletCommands.Adjustment command, boolean approved) {
        String key = idempotency.requireKey(idempotencyKey);
        UUID accountId = Inputs.uuid(command.accountId(), "accountId");
        Direction direction = Inputs.requiredEnum(Direction.class, command.direction(), "direction");
        String appCode = Inputs.required(command.appCode(), "appCode");
        String reason = Inputs.required(command.reason(), "reason");
        Money amount = Inputs.positiveAmount(command.amount());
        if (!approved) {
            approvals.requireDirectAllowed(amount);
        }
        appPolicy.requireKnown(appCode);
        CommandContext ctx = CommandContext.of(admin, key,
                idempotency.hash(JournalType.ADJUSTMENT, accountId, direction, amount, appCode, reason), correlationId);
        return posting.adjust(ctx, accountId, direction, amount, appCode, reason);
    }

    /** Reverses a journal (REVERSAL). */
    public JournalView reverse(CallerIdentity admin, String idempotencyKey, String correlationId,
                               WalletCommands.Reversal command) {
        String key = idempotency.requireKey(idempotencyKey);
        UUID journalId = Inputs.pathId(command.journalId(), "Journal");
        String reason = Inputs.required(command.reason(), "reason");
        CommandContext ctx = CommandContext.of(admin, key,
                idempotency.hash(JournalType.REVERSAL, journalId, reason), correlationId);
        Optional<JournalView> replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        periods.requireOpen(admin.tenantId(), journalId);
        return posting.reverse(ctx, journalId, reason);
    }
}
