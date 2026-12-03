package com.railcab.wallet.application;

import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.application.view.PageResult;
import com.railcab.wallet.application.view.PartnerFloatSummary;
import com.railcab.wallet.domain.FloatNotificationCodes;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Account;
import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.Direction;
import com.railcab.wallet.domain.model.FloatTerms;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.model.LedgerEntry;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.PartnerFloat;
import com.railcab.wallet.domain.port.AccountRepository;
import com.railcab.wallet.domain.port.FloatNotifier;
import com.railcab.wallet.domain.port.FloatTermsRepository;
import com.railcab.wallet.domain.port.JournalRepository;
import com.railcab.wallet.domain.port.UserDirectory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

import static com.railcab.wallet.application.PartnerFloatConstants.*;
import static com.railcab.wallet.application.WalletApplicationConstants.*;

/**
 * The prepaid float of a partner (franchise owner) or franchise agent/driver, with an optional credit limit. It is the existing
 * {@code AGENT_FLOAT} account (one per user per organization, created on first use), so the balance, the credit-limit floor
 * ({@code balance >= -creditLimit}), the freeze and the statement all come for free. This use case adds the postings other services
 * and admins need (sale/fee debit, credit, settlement, internal top-up), the float summary, the alert threshold and the
 * notifications. Every posting is idempotent on its key; the organization always comes from the caller's token.
 *
 * <p>Notifications go out after the posting has committed and never fail it: a low-balance notice once per crossing of the
 * threshold (the posting's balance before was at or above it, after is below), and a limit-exceeded notice when a debit is refused.
 */
@Service
public class PartnerFloatUseCase {

    private static final Logger log = LoggerFactory.getLogger(PartnerFloatUseCase.class);

    private final PostingService posting;
    private final AccountRepository accounts;
    private final FloatTermsRepository terms;
    private final JournalRepository journals;
    private final FloatNotifier notifier;
    private final AppPolicy appPolicy;
    private final IdempotencyService idempotency;
    private final UserDirectory directory;
    private final AdminAuditRecorder audit;
    private final Clock clock;
    private final TransactionTemplate tx;

    public PartnerFloatUseCase(PostingService posting, AccountRepository accounts, FloatTermsRepository terms,
                               JournalRepository journals, FloatNotifier notifier, AppPolicy appPolicy,
                               IdempotencyService idempotency, UserDirectory directory, AdminAuditRecorder audit,
                               Clock clock, PlatformTransactionManager transactionManager) {
        this.posting = posting;
        this.accounts = accounts;
        this.terms = terms;
        this.journals = journals;
        this.notifier = notifier;
        this.appPolicy = appPolicy;
        this.idempotency = idempotency;
        this.directory = directory;
        this.audit = audit;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
    }

    // ------------------------------------------------------------------ reads

    /** @return the float of a holder in the organization (zeros and ACTIVE when they have none yet) */
    public PartnerFloatSummary summary(String tenantId, String userId) {
        String holder = Inputs.required(userId, "userId");
        return accounts.find(AccountKey.party(tenantId, AccountType.AGENT_FLOAT, holder))
                .map(a -> PartnerFloatSummary.of(new PartnerFloat(a, terms.find(tenantId, a.id()).orElse(null))))
                .orElseGet(() -> PartnerFloatSummary.none(holder));
    }

    /** @return the organization's active floats below their alert threshold, lowest balance first */
    public PageResult<PartnerFloatSummary> belowAlert(String tenantId, WalletQueryService.Paging paging) {
        long total = terms.countBelowAlert(tenantId);
        var rows = terms.belowAlert(tenantId, paging.page() * paging.size(), paging.size());
        return PageResult.of(rows.stream().map(PartnerFloatSummary::of).toList(), paging.page(), paging.size(), total);
    }

    // ------------------------------------------------------------------ postings

    /** PARTNER_FLOAT_DEBIT: a sale or fee charged to the float, refused (409 FLOAT_LIMIT_EXCEEDED) beyond balance + credit limit. */
    public JournalView debit(CallerIdentity caller, String idempotencyKey, String correlationId,
                             WalletCommands.PartnerFloatMove command) {
        return move(caller, JournalType.PARTNER_FLOAT_DEBIT, Direction.DEBIT, idempotencyKey, correlationId, command, false);
    }

    /** PARTNER_FLOAT_CREDIT: a fee or sale given back to the float. */
    public JournalView credit(CallerIdentity caller, String idempotencyKey, String correlationId,
                              WalletCommands.PartnerFloatMove command) {
        return move(caller, JournalType.PARTNER_FLOAT_CREDIT, Direction.CREDIT, idempotencyKey, correlationId, command, false);
    }

    /** AGENT_FLOAT_TOPUP requested by another service (the money was received outside the wallet). */
    public JournalView topUp(CallerIdentity caller, String idempotencyKey, String correlationId,
                             WalletCommands.PartnerFloatMove command) {
        String key = idempotency.requireKey(idempotencyKey);
        String userId = Inputs.required(command.userId(), "userId");
        String appCode = Inputs.required(command.appCode(), "appCode");
        Money amount = Inputs.positiveAmount(command.amount());
        String reason = command.description() == null || command.description().isBlank()
                ? DEFAULT_TOP_UP_REASON : command.description().trim();
        CommandContext ctx = CommandContext.of(caller, key, idempotency.hash(JournalType.AGENT_FLOAT_TOPUP, userId, amount,
                appCode, reason, command.referenceType(), command.referenceId()), correlationId);
        Optional<JournalView> replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        appPolicy.requireIssuer(appCode);
        return posting.floatTopUp(ctx, userId, appCode, amount, reason);
    }

    /** PARTNER_FLOAT_SETTLEMENT requested by another service; the settlement's direction is the float's side. */
    public JournalView settlement(CallerIdentity caller, String idempotencyKey, String correlationId,
                                  WalletCommands.PartnerFloatSettlement command) {
        Direction side = Inputs.requiredEnum(Direction.class, command.direction(), "direction");
        return move(caller, JournalType.PARTNER_FLOAT_SETTLEMENT, side, idempotencyKey, correlationId,
                new WalletCommands.PartnerFloatMove(command.userId(), command.appCode(), command.amount(),
                        command.referenceType(), command.referenceId(), command.description()), false);
    }

    /** PARTNER_FLOAT_SETTLEMENT by an admin, with a mandatory reason; the holder must be a member of the organization. */
    public JournalView adminSettlement(CallerIdentity admin, String idempotencyKey, String correlationId,
                                       WalletCommands.PartnerFloatSettlement command) {
        Direction side = Inputs.requiredEnum(Direction.class, command.direction(), "direction");
        Inputs.required(command.description(), "reason");
        return move(admin, JournalType.PARTNER_FLOAT_SETTLEMENT, side, idempotencyKey, correlationId,
                new WalletCommands.PartnerFloatMove(command.userId(), command.appCode(), command.amount(), null, null,
                        command.description()), true);
    }

    private JournalView move(CallerIdentity caller, JournalType type, Direction floatSide, String idempotencyKey,
                             String correlationId, WalletCommands.PartnerFloatMove command, boolean verifyMember) {
        String key = idempotency.requireKey(idempotencyKey);
        String userId = Inputs.required(command.userId(), "userId");
        String appCode = Inputs.required(command.appCode(), "appCode");
        Money amount = Inputs.positiveAmount(command.amount());
        String description = command.description() == null ? null : command.description().trim();
        CommandContext ctx = CommandContext.of(caller, key, idempotency.hash(type, floatSide, userId, appCode, amount,
                command.referenceType(), command.referenceId(), description), correlationId);
        Optional<JournalView> replay = posting.findReplay(ctx);
        if (replay.isPresent()) {
            return replay.get();
        }
        appPolicy.requireEnabled(appCode);
        if (verifyMember) {
            OrganizationPeople.requireMember(directory, caller.tenantId(), userId);
        }
        JournalView posted;
        try {
            posted = posting.partnerFloat(ctx, type, userId, appCode, floatSide, amount, command.referenceType(),
                    command.referenceId(), description);
        } catch (WalletDomainException e) {
            if (e.errorCode() == WalletErrorCode.FLOAT_LIMIT_EXCEEDED) {
                noticeLimitExceeded(ctx, userId, amount);
            }
            throw e;
        }
        if (!posted.replayed()) {
            noticeIfCrossed(ctx.tenantId(), userId, posted, correlationId);
        }
        return posted;
    }

    // ------------------------------------------------------------------ alert threshold

    /**
     * Sets or clears (null threshold) the minimum-balance alert threshold of a holder's float, creating the float when needed.
     * Audited with before/after and the mandatory reason.
     */
    public PartnerFloatSummary setAlertThreshold(CallerIdentity admin, String correlationId,
                                                 WalletCommands.AlertThreshold command) {
        String userId = Inputs.required(command.userId(), "userId");
        String reason = Inputs.required(command.reason(), "reason");
        if (reason.length() > MAX_REASON) {
            throw Inputs.invalid("reason must be at most " + MAX_REASON + " characters");
        }
        Money threshold = Inputs.optionalAmount(command.threshold());
        if (threshold != null && threshold.isNegative()) {
            throw Inputs.invalid("threshold must not be negative");
        }
        OrganizationPeople.requireMember(directory, admin.tenantId(), userId);
        tx.executeWithoutResult(status -> {
            var now = clock.instant();
            UUID id = accounts.ensure(AccountKey.party(admin.tenantId(), AccountType.AGENT_FLOAT, userId), now);
            Money before = terms.find(admin.tenantId(), id).map(FloatTerms::alertThreshold).orElse(null);
            terms.saveAlertThreshold(admin.tenantId(), id, threshold, now);
            audit.record(admin, ACTION_ALERT_THRESHOLD, TARGET_ACCOUNT, id.toString(),
                    Metadata.of(KEY_ALERT_THRESHOLD, before == null ? null : before.toString()),
                    Metadata.of(KEY_ALERT_THRESHOLD, threshold == null ? null : threshold.toString()), reason, correlationId);
        });
        return summary(admin.tenantId(), userId);
    }

    // ------------------------------------------------------------------ notifications (best effort)

    /** Sends one low-balance notice when this posting moved the balance from at/above the threshold to below it. */
    private void noticeIfCrossed(String tenantId, String userId, JournalView posted, String correlationId) {
        try {
            Optional<Account> account = accounts.find(AccountKey.party(tenantId, AccountType.AGENT_FLOAT, userId));
            if (account.isEmpty()) {
                return;
            }
            Money threshold = terms.find(tenantId, account.get().id()).map(FloatTerms::alertThreshold).orElse(null);
            if (threshold == null) {
                return;
            }
            Optional<LedgerEntry> entry = journals.entries(UUID.fromString(posted.journalId())).stream()
                    .filter(e -> e.accountId().equals(account.get().id())).findFirst();
            if (entry.isEmpty()) {
                return;
            }
            Money after = entry.get().balanceAfter();
            Money before = entry.get().direction() == account.get().normalSide()
                    ? after.minus(entry.get().amount()) : after.plus(entry.get().amount());
            if (after.lessThan(threshold) && !before.lessThan(threshold)) {
                notifier.notifyHolder(new FloatNotifier.FloatNotice(tenantId, userId, account.get().id().toString(),
                        FloatNotificationCodes.LOW_BALANCE, after, threshold, account.get().creditLimit(), null,
                        NOTICE_LOW_BALANCE + posted.journalId(), correlationId));
            }
        } catch (RuntimeException e) {
            log.warn("Low-balance check after journal {} failed: {}", posted.journalId(), e.toString());
        }
    }

    private void noticeLimitExceeded(CommandContext ctx, String userId, Money amount) {
        try {
            Optional<Account> account = accounts.find(AccountKey.party(ctx.tenantId(), AccountType.AGENT_FLOAT, userId));
            if (account.isEmpty()) {
                return;
            }
            Money threshold = terms.find(ctx.tenantId(), account.get().id()).map(FloatTerms::alertThreshold).orElse(null);
            notifier.notifyHolder(new FloatNotifier.FloatNotice(ctx.tenantId(), userId, account.get().id().toString(),
                    FloatNotificationCodes.LIMIT_EXCEEDED, account.get().balance(), threshold, account.get().creditLimit(),
                    amount, NOTICE_LIMIT_EXCEEDED + ctx.tenantId() + ":" + userId + ":" + ctx.idempotencyKey(),
                    ctx.correlationId()));
        } catch (RuntimeException e) {
            log.warn("Limit-exceeded notice for {} failed: {}", userId, e.toString());
        }
    }
}
