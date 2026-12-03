package com.railcab.wallet.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.wallet.application.view.JournalView;
import com.railcab.wallet.application.view.PageResult;
import com.railcab.wallet.application.view.PayoutBalanceView;
import com.railcab.wallet.application.view.PayoutView;
import com.railcab.wallet.application.view.ViewFormat;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Account;
import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountStatus;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.EarningsPayout;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.model.OwnerType;
import com.railcab.wallet.domain.model.PayoutStatus;
import com.railcab.wallet.domain.port.AccountRepository;
import com.railcab.wallet.domain.port.ApprovalWorkflow;
import com.railcab.wallet.domain.port.PayoutRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static com.railcab.wallet.application.ApprovalConstants.*;
import static com.railcab.wallet.application.PayoutConstants.*;

/**
 * Payouts of an agent's or a franchise's settled earnings (docs/FRANCHISE_PLAN.md step 9). The agent (their AGENT_EARNINGS) or the
 * franchise (its FRANCHISE_EARNINGS, asked by someone whose token lists the franchise) asks for an amount no larger than the settled
 * balance less what is already reserved; a payout at or above {@code railcab.wallet.payout.approval-threshold} (default 0: every
 * payout) goes to a second person through Rider_WorkflowService, with the requester as maker. Once approved, an EARNINGS_PAYOUT journal
 * moves the money to SYS_PAYOUT_CLEARING; staff then mark it paid, or returned (EARNINGS_PAYOUT_RETURN puts it back), or reject one
 * still waiting. A request is idempotent on the requester's key; every step is conditional on the current status.
 */
@Service
public class PayoutUseCase {

    private static final Logger log = LoggerFactory.getLogger(PayoutUseCase.class);

    private final PayoutRepository payouts;
    private final AccountRepository accounts;
    private final PostingService posting;
    private final AppPolicy appPolicy;
    private final IdempotencyService idempotency;
    private final ApprovalWorkflow workflow;
    private final ApprovalSigner signer;
    private final PayoutSettings settings;
    private final ObjectMapper json;
    private final Clock clock;
    private final TransactionTemplate tx;
    private final String callbackBaseUrl;

    public PayoutUseCase(PayoutRepository payouts, AccountRepository accounts, PostingService posting, AppPolicy appPolicy,
                         IdempotencyService idempotency, ApprovalWorkflow workflow, ApprovalSigner signer, PayoutSettings settings,
                         ObjectMapper json, Clock clock, PlatformTransactionManager transactionManager,
                         @Value("${railcab.wallet.approval.callback-base-url:}") String callbackBaseUrl) {
        this.payouts = payouts;
        this.accounts = accounts;
        this.posting = posting;
        this.appPolicy = appPolicy;
        this.idempotency = idempotency;
        this.workflow = workflow;
        this.signer = signer;
        this.settings = settings;
        this.json = json;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
        this.callbackBaseUrl = callbackBaseUrl == null ? "" : callbackBaseUrl.trim().replaceAll(TRAILING_SLASHES, "");
    }

    // ---- requests (self) ----------------------------------------------------------------------------------------------

    /** An agent asks for a payout of their own settled earnings. */
    public PayoutView requestAgent(CallerIdentity agent, String bearer, String idempotencyKey, String appCode, java.math.BigDecimal amount,
                                   String note) {
        return request(agent, bearer, idempotencyKey, OwnerType.AGENT, agent.userId(), appCode, amount, note);
    }

    /** Someone whose token lists the franchise asks for a payout of the franchise's settled earnings. */
    public PayoutView requestFranchise(CallerIdentity caller, String bearer, String idempotencyKey, String franchiseId, String appCode,
                                       java.math.BigDecimal amount, String note) {
        return request(caller, bearer, idempotencyKey, OwnerType.FRANCHISE, requireOwnFranchise(caller, franchiseId), appCode, amount, note);
    }

    /** The caller's own (agent) payouts, newest first. */
    public PageResult<PayoutView> myPayouts(CallerIdentity agent, WalletQueryService.Paging paging) {
        return list(agent.tenantId(), OwnerType.AGENT, agent.userId(), null, paging);
    }

    /** A franchise's payouts, for someone whose token lists the franchise. */
    public PageResult<PayoutView> franchisePayouts(CallerIdentity caller, String franchiseId, WalletQueryService.Paging paging) {
        return list(caller.tenantId(), OwnerType.FRANCHISE, requireOwnFranchise(caller, franchiseId), null, paging);
    }

    /** What the agent may withdraw. */
    public PayoutBalanceView myBalance(CallerIdentity agent) {
        return balance(agent.tenantId(), OwnerType.AGENT, agent.userId());
    }

    /** What the franchise may withdraw. */
    public PayoutBalanceView franchiseBalance(CallerIdentity caller, String franchiseId) {
        return balance(caller.tenantId(), OwnerType.FRANCHISE, requireOwnFranchise(caller, franchiseId));
    }

    /**
     * What an agent or a franchise has earned and may withdraw, for a service (Rider_FranchiseService's "my earnings"). The service has
     * already checked that the person asking may see this owner; the organization is the service call's own.
     */
    public PayoutBalanceView earningsBalance(String tenantId, String ownerType, String ownerId) {
        return balance(tenantId, payoutOwner(ownerType), Inputs.required(ownerId, "ownerId"));
    }

    /** An agent's or a franchise's payouts, newest first, for a service that has checked who may see them. */
    public PageResult<PayoutView> ownerPayouts(String tenantId, String ownerType, String ownerId, WalletQueryService.Paging paging) {
        return list(tenantId, payoutOwner(ownerType), Inputs.required(ownerId, "ownerId"), null, paging);
    }

    /** @return AGENT or FRANCHISE, the only owners whose earnings are paid out; anything else is a VALIDATION_ERROR */
    static OwnerType payoutOwner(String ownerType) {
        OwnerType type = Inputs.optionalEnum(OwnerType.class, ownerType, "ownerType");
        if (type != OwnerType.AGENT && type != OwnerType.FRANCHISE) {
            throw Inputs.invalid("ownerType must be AGENT or FRANCHISE");
        }
        return type;
    }

    private PayoutView request(CallerIdentity caller, String bearer, String idempotencyKey, OwnerType ownerType, String ownerId,
                               String appCode, java.math.BigDecimal requested, String note) {
        String key = idempotency.requireKey(idempotencyKey);
        String app = Inputs.required(appCode, "appCode");
        Money amount = Inputs.positiveAmount(requested);
        String text = note == null || note.isBlank() ? null : note.trim();
        if (text != null && text.length() > MAX_TEXT) {
            throw Inputs.invalid("note is longer than " + MAX_TEXT + " characters");
        }
        String hash = idempotency.hash(HASH_LABEL, ownerType, ownerId, app, amount, text);
        var existing = payouts.findByKey(caller.tenantId(), caller.userId(), key);
        if (existing.isPresent()) {
            return replay(existing.get(), hash);
        }
        appPolicy.requireEnabled(app);
        boolean approval = settings.requiresApproval(amount);
        if (approval) {
            requireApprovalConfigured(bearer);
        }
        AccountType earningsType = EarningsPayout.earningsAccountOf(ownerType);
        Instant now = clock.instant();
        EarningsPayout payout = new EarningsPayout(UUID.randomUUID(), caller.tenantId(), ownerType, ownerId, app, amount,
                PayoutStatus.PENDING_APPROVAL, caller.userId(), key, hash, text, null, null, null, null, null, null, now, now);
        Boolean inserted;
        try {
            inserted = tx.execute(status -> {
                // the earnings account is locked while the balance is checked and the payout reserved, so two requests can not both
                // reserve the same money
                UUID accountId = accounts.ensure(AccountKey.party(caller.tenantId(), earningsType, ownerId), now);
                Account account = accounts.lock(accountId);
                if (account.status() != AccountStatus.ACTIVE) {
                    throw new WalletDomainException(WalletErrorCode.ACCOUNT_FROZEN, "The earnings account is " + account.status());
                }
                Money available = account.balance().minus(payouts.reserved(caller.tenantId(), ownerType, ownerId));
                if (available.lessThan(amount)) {
                    throw new WalletDomainException(WalletErrorCode.INSUFFICIENT_BALANCE,
                            "Only " + (available.isNegative() ? Money.ZERO : available) + " of settled earnings can be paid out");
                }
                return payouts.insert(payout);
            });
        } catch (RuntimeException e) {
            if (LockTimeouts.isLockTimeout(e)) {
                // rolled back, nothing reserved: the caller retries with the same key
                throw new WalletDomainException(WalletErrorCode.BUSY, WalletApplicationConstants.BUSY_MESSAGE);
            }
            throw e;
        }
        if (!Boolean.TRUE.equals(inserted)) {
            // a concurrent request under the same key won: answer with its payout
            return replay(payouts.findByKey(caller.tenantId(), caller.userId(), key).orElseThrow(() -> notFound()), hash);
        }
        if (!approval) {
            approve(payout, AUTO_APPROVER);
            return PayoutView.of(require(payout.id()), false);
        }
        try {
            String changeRequestId = submit(payout, bearer);
            payouts.setChangeRequest(payout.id(), changeRequestId, clock.instant());
        } catch (RuntimeException e) {
            // nothing was sent for approval and no money moved: free the reservation so the same key can be retried
            payouts.delete(payout.id());
            throw e;
        }
        log.info("wallet.payout.requested tenant={} owner-type={} payout={}", caller.tenantId(), ownerType, payout.id());
        return PayoutView.of(require(payout.id()), false);
    }

    private String submit(EarningsPayout p, String bearer) {
        String amountText = p.amount().value().toPlainString();
        String reason = p.note() == null ? NO_NOTE : p.note();
        String subject = p.id().toString();
        Map<String, Object> after = new LinkedHashMap<>();
        after.put(FIELD_ACTION, ACTION_PAYOUT);
        after.put(FIELD_TENANT_ID, p.tenantId());
        after.put(FIELD_SUBJECT, subject);
        after.put(FIELD_OWNER_TYPE, p.ownerType().name());
        after.put(FIELD_OWNER_ID, p.ownerId());
        after.put(FIELD_AMOUNT, amountText);
        after.put(FIELD_APP_CODE, p.appCode());
        after.put(FIELD_REASON, reason);
        after.put(FIELD_REQUESTED_BY, p.requestedBy());
        after.put(FIELD_REQUEST_KEY, subject);
        after.put(FIELD_SIGNATURE, signer.sign(ACTION_PAYOUT, p.tenantId(), subject, p.ownerType().name() + ":" + p.ownerId(), amountText,
                p.appCode(), reason, p.requestedBy(), subject));
        Map<String, Object> before = Map.of(FIELD_POSTED, false, FIELD_REQUEST_KEY, subject);
        String title = "Payout " + amountText + " " + p.appCode() + " to " + p.ownerType().name().toLowerCase(java.util.Locale.ROOT)
                + " " + p.ownerId();
        return workflow.submit(new ApprovalWorkflow.Submission(PAYOUT_SUBJECT_TYPE, subject, title, reason, before, after,
                callbackBaseUrl + PAYOUT_APPLY_PATH, settings.flowKey()), bearer).changeRequestId();
    }

    // ---- approval (Workflow callback) ------------------------------------------------------------------------------

    /**
     * Called by the approval process after a payout was approved, with the stored request. Verifies it is one this wallet signed and
     * still matches the payout, then posts the EARNINGS_PAYOUT journal once. A refusal throws {@link WalletDomainException} (409,
     * not retried); an infrastructure failure propagates and is retried by the approval process.
     */
    public PayoutView applyApproval(String body) {
        JsonNode root;
        try {
            root = json.readTree(body);
        } catch (JsonProcessingException e) {
            throw Inputs.invalid("The approved request could not be read");
        }
        JsonNode after = root.path(FIELD_AFTER);
        String action = text(after, FIELD_ACTION);
        String tenant = text(after, FIELD_TENANT_ID);
        String subject = text(after, FIELD_SUBJECT);
        String owner = text(after, FIELD_OWNER_TYPE) + ":" + text(after, FIELD_OWNER_ID);
        String amount = text(after, FIELD_AMOUNT);
        String app = text(after, FIELD_APP_CODE);
        String reason = text(after, FIELD_REASON);
        String maker = text(after, FIELD_REQUESTED_BY);
        String requestKey = text(after, FIELD_REQUEST_KEY);
        if (!ACTION_PAYOUT.equals(action)
                || !signer.verify(text(after, FIELD_SIGNATURE), action, tenant, subject, owner, amount, app, reason, maker, requestKey)) {
            throw new WalletDomainException(WalletErrorCode.FORBIDDEN, "The approved request is not one this wallet created");
        }
        EarningsPayout payout = payouts.findById(Inputs.pathId(subject, "Payout")).filter(p -> p.tenantId().equals(tenant))
                .orElseThrow(PayoutUseCase::notFound);
        if (!payout.amount().equals(Money.of(amount)) || !payout.appCode().equals(app) || !payout.requestedBy().equals(maker)
                || !(payout.ownerType().name() + ":" + payout.ownerId()).equals(owner)) {
            throw new WalletDomainException(WalletErrorCode.FORBIDDEN, "The approved request does not match the payout");
        }
        String approvedBy = root.hasNonNull(FIELD_APPROVED_BY) ? root.get(FIELD_APPROVED_BY).asText() : UNKNOWN_APPROVER;
        if (approvedBy.equals(payout.requestedBy())) {
            throw new WalletDomainException(WalletErrorCode.FOUR_EYES_REQUIRED, "The person who asked for a payout can not approve it");
        }
        approve(payout, approvedBy);
        return PayoutView.of(require(payout.id()), false);
    }

    /** Claims the payout for approval and posts its journal; a payout already approved only gets its journal (once). */
    private void approve(EarningsPayout payout, String approvedBy) {
        Instant now = clock.instant();
        if (!payouts.claimApproval(payout.id(), approvedBy, now)) {
            EarningsPayout current = require(payout.id());
            if (current.status() != PayoutStatus.APPROVED) {
                throw new WalletDomainException(WalletErrorCode.PAYOUT_STATE, "The payout is " + current.status());
            }
            if (current.payoutJournalId() != null) {
                return; // approved and posted already: a repeated callback
            }
        }
        String key = PAYOUT_KEY_PREFIX + payout.id();
        JournalView journal;
        try {
            journal = posting.earningsPayout(CommandContext.system(payout.tenantId(), key, idempotency.hash(key), null),
                    payout.earningsAccountType(), payout.ownerId(), payout.appCode(), payout.amount(), payout.id().toString(), false);
        } catch (WalletDomainException e) {
            // refused (frozen, not enough settled earnings): back to waiting, so staff can reject it; nothing moved
            payouts.revertApproval(payout.id(), clock.instant());
            throw e;
        }
        payouts.setPayoutJournal(payout.id(), UUID.fromString(journal.journalId()), clock.instant());
        log.info("wallet.payout.approved tenant={} payout={} journal={}", payout.tenantId(), payout.id(), journal.journalId());
    }

    // ---- staff ---------------------------------------------------------------------------------------------------------

    /** The organization's payouts, optionally of one owner type, owner and status. */
    public PageResult<PayoutView> adminList(CallerIdentity admin, String ownerType, String ownerId, String status,
                                            WalletQueryService.Paging paging) {
        return list(admin.tenantId(), Inputs.optionalEnum(OwnerType.class, ownerType, "ownerType"),
                ownerId == null || ownerId.isBlank() ? null : ownerId.trim(),
                Inputs.optionalEnum(PayoutStatus.class, status, "status"), paging);
    }

    /** One payout of the organization. */
    public PayoutView adminGet(CallerIdentity admin, String payoutId) {
        return PayoutView.of(inTenant(admin, payoutId), false);
    }

    /** The bank confirmed an approved payout. Repeating it with the same reference answers the paid payout again. */
    public PayoutView markPaid(CallerIdentity admin, String payoutId, String bankReference) {
        EarningsPayout payout = inTenant(admin, payoutId);
        String reference = Inputs.required(bankReference, "bankReference");
        if (reference.length() > MAX_BANK_REFERENCE) {
            throw Inputs.invalid("bankReference is longer than " + MAX_BANK_REFERENCE + " characters");
        }
        if (!payouts.markPaid(payout.id(), reference, clock.instant())) {
            EarningsPayout current = require(payout.id());
            if (current.status() == PayoutStatus.PAID && reference.equals(current.bankReference())) {
                return PayoutView.of(current, true);
            }
            throw new WalletDomainException(WalletErrorCode.PAYOUT_STATE, "Only an approved payout can be marked paid; it is " + current.status());
        }
        return PayoutView.of(require(payout.id()), false);
    }

    /**
     * The bank sent an approved or paid payout back: an EARNINGS_PAYOUT_RETURN journal puts the money back in the earnings (once,
     * keyed by the payout), then the payout is RETURNED. A repeat answers the returned payout again.
     */
    public PayoutView markReturned(CallerIdentity admin, String idempotencyKey, String payoutId, String reason) {
        idempotency.requireKey(idempotencyKey);
        EarningsPayout payout = inTenant(admin, payoutId);
        String why = Inputs.required(reason, "reason");
        if (why.length() > MAX_TEXT) {
            throw Inputs.invalid("reason is longer than " + MAX_TEXT + " characters");
        }
        if (payout.status() == PayoutStatus.RETURNED) {
            return PayoutView.of(payout, true);
        }
        if ((payout.status() != PayoutStatus.APPROVED && payout.status() != PayoutStatus.PAID) || payout.payoutJournalId() == null) {
            throw new WalletDomainException(WalletErrorCode.PAYOUT_STATE, "Only an approved or paid payout can be returned; it is "
                    + payout.status());
        }
        String key = PAYOUT_RETURN_KEY_PREFIX + payout.id();
        JournalView journal = posting.earningsPayout(CommandContext.system(payout.tenantId(), key, idempotency.hash(key), null),
                payout.earningsAccountType(), payout.ownerId(), payout.appCode(), payout.amount(), payout.id().toString(), true);
        if (!payouts.markReturned(payout.id(), UUID.fromString(journal.journalId()), why, clock.instant())) {
            EarningsPayout current = require(payout.id());
            if (current.status() != PayoutStatus.RETURNED) {
                throw new WalletDomainException(WalletErrorCode.PAYOUT_STATE, "The payout is " + current.status());
            }
        }
        log.info("wallet.payout.returned tenant={} payout={} journal={}", payout.tenantId(), payout.id(), journal.journalId());
        return PayoutView.of(require(payout.id()), false);
    }

    /** Rejects a payout still waiting for approval (for example one refused in Workflow): its reservation is freed. */
    public PayoutView reject(CallerIdentity admin, String payoutId, String reason) {
        EarningsPayout payout = inTenant(admin, payoutId);
        String why = Inputs.required(reason, "reason");
        if (why.length() > MAX_TEXT) {
            throw Inputs.invalid("reason is longer than " + MAX_TEXT + " characters");
        }
        if (!payouts.reject(payout.id(), why, clock.instant())) {
            EarningsPayout current = require(payout.id());
            if (current.status() == PayoutStatus.REJECTED) {
                return PayoutView.of(current, true);
            }
            throw new WalletDomainException(WalletErrorCode.PAYOUT_STATE, "Only a payout waiting for approval can be rejected; it is "
                    + current.status());
        }
        return PayoutView.of(require(payout.id()), false);
    }

    // ---- helpers -------------------------------------------------------------------------------------------------------

    private PageResult<PayoutView> list(String tenantId, OwnerType ownerType, String ownerId, PayoutStatus status,
                                        WalletQueryService.Paging paging) {
        PayoutRepository.Page page = payouts.page(tenantId, ownerType, ownerId, status, paging.page(), paging.size());
        return PageResult.of(page.content().stream().map(p -> PayoutView.of(p, false)).toList(), paging.page(), paging.size(),
                page.total());
    }

    private PayoutBalanceView balance(String tenantId, OwnerType ownerType, String ownerId) {
        AccountType earningsType = EarningsPayout.earningsAccountOf(ownerType);
        Money settled = accounts.find(AccountKey.party(tenantId, earningsType, ownerId)).map(Account::balance).orElse(Money.ZERO);
        Money pending = accounts.find(AccountKey.party(tenantId, earningsType.pendingTwin(), ownerId)).map(Account::balance)
                .orElse(Money.ZERO);
        Money reserved = payouts.reserved(tenantId, ownerType, ownerId);
        Money available = settled.minus(reserved);
        return new PayoutBalanceView(ownerType.name(), ownerId, ViewFormat.amount(settled), ViewFormat.amount(pending),
                ViewFormat.amount(reserved), ViewFormat.amount(available.isNegative() ? Money.ZERO : available));
    }

    private static String requireOwnFranchise(CallerIdentity caller, String franchiseId) {
        String id = Inputs.required(franchiseId, "franchiseId");
        if (!caller.hasFranchise(id)) {
            // the franchise is not one of the caller's active franchises in this organization
            throw new WalletDomainException(WalletErrorCode.FORBIDDEN, "This franchise is not one of yours");
        }
        return id;
    }

    private void requireApprovalConfigured(String bearer) {
        if (callbackBaseUrl.isBlank()) {
            throw new WalletDomainException(WalletErrorCode.DOWNSTREAM_UNAVAILABLE,
                    "Approval is not configured (railcab.wallet.approval.callback-base-url). Nothing was asked for.");
        }
        if (bearer == null || bearer.isBlank()) {
            throw new WalletDomainException(WalletErrorCode.FORBIDDEN, "A user token is required");
        }
    }

    private static PayoutView replay(EarningsPayout payout, String hash) {
        if (!payout.requestHash().equals(hash)) {
            throw new WalletDomainException(WalletErrorCode.IDEMPOTENCY_CONFLICT, "Idempotency-Key was already used for a different request");
        }
        return PayoutView.of(payout, true);
    }

    private EarningsPayout inTenant(CallerIdentity admin, String payoutId) {
        return payouts.findById(Inputs.pathId(payoutId, "Payout")).filter(p -> p.tenantId().equals(admin.tenantId()))
                .orElseThrow(PayoutUseCase::notFound);
    }

    private EarningsPayout require(UUID id) {
        return payouts.findById(id).orElseThrow(PayoutUseCase::notFound);
    }

    private static WalletDomainException notFound() {
        return new WalletDomainException(WalletErrorCode.NOT_FOUND, "Payout not found");
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull() || value.asText().isBlank()) {
            throw Inputs.invalid("The approved request is missing " + field);
        }
        return value.asText();
    }
}
