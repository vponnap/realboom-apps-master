package com.railcab.franchise.application;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.CoreSettings;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.ApplicationView;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.franchise.domain.commission.CommissionConstants;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.earnings.EarningsOwnerType;
import com.railcab.franchise.domain.earnings.WalletEarnings;
import com.railcab.franchise.domain.payout.PayoutConstants;
import com.railcab.franchise.domain.payout.PayoutDisburser;
import com.railcab.franchise.domain.payout.PayoutRequest;
import com.railcab.franchise.domain.payout.PayoutRequestStore;
import com.railcab.franchise.domain.payout.PayoutRule;
import com.railcab.franchise.domain.payout.PayoutStatus;
import com.railcab.franchise.domain.rule.ScopeResolver.Resolved;

/**
 * Payouts. A new payout is a facade over the wallet (the only ledger of money): Franchise checks that the caller has a part in the
 * franchise and that the payout rule in force (franchise, then platform) allows the amount (its minimum), then asks the wallet, which
 * checks the settled earnings less payouts waiting, reserves them and sends the payout for a second person's approval. Franchise's
 * own ledger is a split log and is never read for a balance. The payout rule's fee is not taken from a wallet payout (the wallet pays
 * the amount asked). The older Franchise payout requests (shadow mode) can still be listed and decided; approving one calls the
 * {@link PayoutDisburser} only when the setting turns disbursement on. Every request and decision is audited.
 */
@Service
public class PayoutService implements PayoutUseCase {

    /** The shares the wallet pays out: a franchise's earnings (its owner asks) and an agent's own earnings. */
    private static final Set<CommissionParty> PAYABLE = EnumSet.of(CommissionParty.OWNER, CommissionParty.AGENT);

    private final PayoutRequestStore requests;
    private final WalletEarnings wallet;
    private final FranchiseStore franchises;
    private final RuleResolver rules;
    private final PayoutDisburser disburser;
    private final CoreSettings settings;
    private final AuditRecorder audit;
    private final Clock clock;

    public PayoutService(PayoutRequestStore requests, WalletEarnings wallet, FranchiseStore franchises, RuleResolver rules,
                         PayoutDisburser disburser, CoreSettings settings, AuditRecorder audit, Clock clock) {
        this.requests = requests;
        this.wallet = wallet;
        this.franchises = franchises;
        this.rules = rules;
        this.disburser = disburser;
        this.settings = settings;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    public WalletEarnings.Payout request(String tenantId, String callerUserId, String callerToken, String idempotencyKey,
                                         RequestCommand command) {
        if (callerUserId == null || callerUserId.isBlank()) {
            throw FranchiseException.invalid("The caller is not identified");
        }
        if (callerToken == null || callerToken.isBlank()) {
            throw FranchiseException.invalid("The caller's token is required");
        }
        if (command.party() == null || !PAYABLE.contains(command.party())) {
            throw FranchiseException.invalid("A payout can be requested for " + PAYABLE);
        }
        if (command.amount() == null || command.amount().signum() <= 0) {
            throw FranchiseException.invalid("The amount must be above zero");
        }
        String currency = RuleInputs.currency(command.currency(), null);
        if (currency == null) {
            throw FranchiseException.invalid("The currency is required");
        }
        // A closed franchise is found too: what people earned in it is still theirs to be paid out.
        FranchiseView franchise = franchises.findIncludingClosed(tenantId, command.franchiseId())
                .orElseThrow(() -> FranchiseException.notFound("Franchise not found: " + command.franchiseId()));
        // Before any rule or amount is looked at: only someone who has a part in this franchise can ask to be paid out of it.
        requireRelated(tenantId, franchise, command.party(), callerUserId);
        BigDecimal amount = command.amount().setScale(CommissionConstants.MONEY_SCALE, RoundingMode.HALF_UP);
        if (amount.signum() <= 0) {
            throw FranchiseException.invalid("The amount must be above zero");
        }
        Optional<PayoutRule> rule = rules.payoutRule(tenantId, command.franchiseId(), null, null, LocalDate.now(clock)).map(Resolved::rule)
                .filter(r -> r.currency().equals(currency));
        if (rule.isPresent() && rule.get().minimumAmount() != null && amount.compareTo(rule.get().minimumAmount()) < 0) {
            throw FranchiseException.invalid("The smallest payout is " + rule.get().minimumAmount() + " " + currency);
        }
        String appCode = appCode(franchise, command.appCode());
        EarningsOwnerType ownerType = command.party() == CommissionParty.OWNER ? EarningsOwnerType.FRANCHISE : EarningsOwnerType.AGENT;
        String ownerId = ownerType == EarningsOwnerType.FRANCHISE ? franchise.unitId() : callerUserId;
        String key = idempotencyKey == null || idempotencyKey.isBlank()
                ? PayoutConstants.IDEMPOTENCY_PREFIX + UUID.randomUUID() : idempotencyKey.trim();
        String note = command.note() == null || command.note().isBlank() ? null : command.note().trim();
        WalletEarnings.Payout payout = wallet.requestPayout(tenantId, ownerType, ownerId, callerToken, key,
                new WalletEarnings.PayoutAsk(appCode, amount, currency, note));
        if (!payout.replayed()) {
            audit.record(new AuditRecorder.Change(tenantId, callerUserId, PayoutConstants.REQUESTED_ACTION,
                    PayoutConstants.WALLET_PAYOUT_SUBJECT, payout.payoutId(), null, payout));
        }
        return payout;
    }

    /**
     * The application whose clearing account pays the payout: the one asked for, which must be one of the franchise's, or the
     * franchise's only application when none is named.
     */
    private static String appCode(FranchiseView franchise, String asked) {
        List<String> codes = franchise.applications() == null ? List.of()
                : franchise.applications().stream().map(ApplicationView::applicationCode).toList();
        if (asked == null || asked.isBlank()) {
            if (codes.size() == 1) {
                return codes.get(0);
            }
            throw FranchiseException.invalid("The application is required");
        }
        String code = asked.trim().toUpperCase(Locale.ROOT);
        return codes.stream().filter(code::equalsIgnoreCase).findFirst()
                .orElseThrow(() -> FranchiseException.invalid("The franchise does not take application " + code));
    }

    /**
     * The caller must be the franchise's owner to be paid as the owner, and have been placed in it to be paid as an agent. Anyone else
     * gets the answer given for a franchise that does not exist, so a franchise's existence and its rules are not revealed to
     * strangers.
     */
    private void requireRelated(String tenantId, FranchiseView franchise, CommissionParty party, String callerUserId) {
        boolean related = switch (party) {
            case OWNER -> callerUserId.equals(franchise.ownerUserId());
            case AGENT -> franchises.wasPlacedIn(tenantId, franchise.unitId(), callerUserId);
            default -> false;
        };
        if (related) {
            return;
        }
        // Someone with no tie to the franchise gets "not found", so ids cannot be probed; someone who belongs to it but asks as a party
        // they are not is told so plainly.
        boolean belongs = callerUserId.equals(franchise.ownerUserId()) || franchises.wasPlacedIn(tenantId, franchise.unitId(), callerUserId);
        if (!belongs) {
            throw FranchiseException.notFound("Franchise not found: " + franchise.unitId());
        }
        throw FranchiseException.forbidden(party == CommissionParty.OWNER
                ? "You are not the owner of this franchise" : "You are not an agent of this franchise");
    }

    @Override
    public PayoutRequest decide(String tenantId, String deciderUserId, String id, Decision decision, String note) {
        if (deciderUserId == null || deciderUserId.isBlank()) {
            throw FranchiseException.invalid("The caller is not identified");
        }
        if (decision == null) {
            throw FranchiseException.invalid("The decision is required");
        }
        PayoutRequest current = requests.find(tenantId, id).orElseThrow(() -> FranchiseException.notFound("Payout request not found: " + id));
        if (deciderUserId.equals(current.partyUserId()) || deciderUserId.equals(current.requestedBy())) {
            throw FranchiseException.forbidden("You cannot decide your own payout request");
        }
        PayoutStatus target = decision == Decision.APPROVE ? PayoutStatus.APPROVED : PayoutStatus.REJECTED;
        if (current.status() == target) {
            return current;
        }
        if (current.status() != PayoutStatus.REQUESTED) {
            throw FranchiseException.conflict("The payout request was already " + current.status().name().toLowerCase(Locale.ROOT));
        }
        String cleanNote = note == null || note.isBlank() ? null : note.trim();
        if (!requests.decide(tenantId, id, target, deciderUserId, cleanNote, clock.instant())) {
            PayoutRequest latest = requests.find(tenantId, id).orElseThrow(() -> FranchiseException.notFound("Payout request not found: " + id));
            if (latest.status() == target) {
                return latest;
            }
            throw FranchiseException.conflict("The payout request was already " + latest.status().name().toLowerCase(Locale.ROOT));
        }
        PayoutRequest decided = requests.find(tenantId, id).orElseThrow();
        audit.record(new AuditRecorder.Change(tenantId, deciderUserId, "PAYOUT_" + target.name(), PayoutConstants.REQUEST_SUBJECT, id, current,
                decided));
        if (target == PayoutStatus.APPROVED && settings.disbursementEnabled()) {
            disburser.disburse(decided);
        }
        return decided;
    }

    @Override
    public Paging.Result<PayoutRequest> list(String tenantId, PayoutRequestStore.Filter filter, Paging.Query page) {
        return requests.list(tenantId, filter, page);
    }
}
