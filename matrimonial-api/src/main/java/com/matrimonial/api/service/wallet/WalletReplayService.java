package com.matrimonial.api.service.wallet;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.config.WalletProperties;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.Referral;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.WalletReplayRequest;
import com.matrimonial.api.dto.WalletReplayResponse;
import com.matrimonial.api.dto.WalletReplayResponse.Item;
import com.matrimonial.api.dto.WalletReplayResponse.Status;
import com.matrimonial.api.exception.InvalidCustomerActivationException;
import com.matrimonial.api.exception.WalletRequestRejectedException;
import com.matrimonial.api.repository.PaymentTransactionRepository;
import com.matrimonial.api.repository.ReferralRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.franchise.FranchiseMatrimonyConstants;
import com.matrimonial.api.service.identity.OrganizationVisibility;
import com.matrimonial.api.service.ops.AuditLogService;
import com.matrimonial.api.service.referral.ReferralRewardService;
import com.matrimonial.api.service.sales.MatrimonySalesConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Matcher;

/**
 * Re-sends wallet postings (agent offline collections, referral rewards) that never reached Rider_WalletService, for
 * exactly the ids an operator names. It adds no new money path: it calls the same code, with the same wallet calls and
 * the same idempotency keys, as the original flow ({@link OfflineCashLedgerService#idempotencyKey},
 * {@link WalletCreditService#referralRewardKey} / {@link WalletCreditService#activationKey}). The wallet keeps one journal
 * per (organization, key), so a posting that already exists is answered with the original journal
 * ({@code replayed=true}) and nothing is added; the same key with a different request is refused (IDEMPOTENCY_CONFLICT).
 * Dry run is the default and makes no wallet call.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class WalletReplayService {

    /** Marker: the reward path decided nothing is owed (reward switched off or referrer gone). */
    private static final WalletJournal NOTHING_OWED = new WalletJournal(null, null, null, false);

    private final PaymentTransactionRepository paymentTransactionRepository;
    private final ReferralRepository referralRepository;
    private final UserRepository userRepository;
    private final OfflineCashLedgerService cashLedger;
    private final ReferralRewardService referralRewardService;
    private final OperationalSettingsService operationalSettingsService;
    private final OrganizationVisibility organizationVisibility;
    private final AuditLogService auditLogService;
    private final WalletProperties walletProperties;

    /** Replays (or, on a dry run, previews) the named collections and referral rewards; one bad item never stops the rest. */
    public WalletReplayResponse replay(String actorUserId, WalletReplayRequest request) {
        if (request.collections().size() > WalletReplayConstants.MAX_IDS_PER_KIND
                || request.referrals().size() > WalletReplayConstants.MAX_IDS_PER_KIND) {
            throw new InvalidCustomerActivationException(
                    "At most " + WalletReplayConstants.MAX_IDS_PER_KIND + " ids of each kind per request");
        }
        if (request.collections().isEmpty() && request.referrals().isEmpty()) {
            throw new InvalidCustomerActivationException("Name at least one profile id or referred user id");
        }
        boolean dryRun = request.isDryRun();
        List<Item> items = new ArrayList<>();
        request.collections().stream().distinct().forEach(id -> items.add(collection(actorUserId, id, dryRun)));
        request.referrals().stream().distinct().forEach(id -> items.addAll(referrals(actorUserId, id, dryRun)));
        Map<Status, Long> counts = new EnumMap<>(Status.class);
        items.forEach(item -> counts.merge(item.status(), 1L, Long::sum));
        Map<String, Long> summary = new LinkedHashMap<>();
        counts.forEach((status, count) -> summary.put(status.name(), count));
        log.info("Wallet replay by {} dryRun={} summary={}", actorUserId, dryRun, summary);
        return new WalletReplayResponse(dryRun, summary, items);
    }

    private Item collection(String actorUserId, String profileId, boolean dryRun) {
        String kind = WalletReplayConstants.KIND_OFFLINE_COLLECTION;
        String key = OfflineCashLedgerService.idempotencyKey(profileId);
        if (!organizationVisibility.callerCanSeeProfileId(profileId)) {
            return new Item(kind, profileId, key, Status.SKIPPED, null, null, "Profile not found in your organization");
        }
        if (cashLedger.postedAsSale(profileId)) {
            // One collection, one journal: a collection booked as an OFFLINE sale never gets the old journal as well.
            return new Item(kind, profileId, key, Status.SKIPPED, null, null, WalletReplayConstants.POSTED_AS_SALE_NOTE);
        }
        Optional<PaymentTransaction> original = paymentTransactionRepository.findByProfileIdOrderByCreatedAtDesc(profileId)
                .stream()
                .filter(t -> t.getGatewayType() == DomainEnums.PaymentGatewayType.OFFLINE
                        && t.getType() == DomainEnums.PaymentTransactionType.ONBOARDING_FEE
                        && t.getGatewayReference() != null
                        && (t.getStatus() == DomainEnums.PaymentStatus.PENDING
                        || t.getStatus() == DomainEnums.PaymentStatus.SUCCEEDED))
                .filter(t -> WalletReplayConstants.AGENT_COLLECTION_REFERENCE.matcher(t.getGatewayReference()).matches())
                .min(Comparator.comparing(PaymentTransaction::getCreatedAt));
        if (original.isEmpty()) {
            return new Item(kind, profileId, key, Status.SKIPPED, null, null,
                    "No agent-collected offline fee is recorded for this profile (fees paid to the team are not posted by agents)");
        }
        PaymentTransaction tx = original.get();
        Matcher parts = WalletReplayConstants.AGENT_COLLECTION_REFERENCE.matcher(tx.getGatewayReference());
        parts.matches();
        String collector = parts.group(2);
        String note = OfflineCashLedgerService.collectionNote(parts.group(1), collector);
        String call = "POST %s collector=%s app=%s amount=%s referenceType=%s referenceId=%s note=\"%s\"".formatted(
                WalletConstants.OFFLINE_COLLECTIONS_PATH, collector, walletProperties.getAppCode(),
                tx.getAmount().toPlainString(), WalletConstants.ONBOARDING_FEE_REFERENCE_TYPE, profileId, note);
        String caution = tx.getStatus() == DomainEnums.PaymentStatus.SUCCEEDED
                ? "Ops already settled this fee: the amount is the one Ops confirmed, check it against what the agent collected. "
                : "";
        if (dryRun) {
            return new Item(kind, profileId, key, Status.WOULD_POST, call, null, caution + "dry run, nothing sent");
        }
        return send(actorUserId, kind, profileId, key, call, caution, DomainEnums.AuditEntityType.PROFILE,
                () -> cashLedger.post(collector, profileId, Money.of(tx.getAmount(), tx.getCurrency()), note));
    }

    private List<Item> referrals(String actorUserId, String referredUserId, boolean dryRun) {
        String kind = WalletReplayConstants.KIND_REFERRAL_REWARD;
        Optional<User> user = userRepository.findById(referredUserId);
        if (user.isEmpty() || !organizationVisibility.callerCanSeeUser(referredUserId)) {
            return List.of(new Item(kind, referredUserId, null, Status.SKIPPED, null, null,
                    "Customer not found in your organization"));
        }
        if (user.get().getAccountStatus() != DomainEnums.AccountStatus.ACTIVE) {
            return List.of(new Item(kind, referredUserId, null, Status.SKIPPED, null, null,
                    "Customer is not activated yet; rewards are paid on activation"));
        }
        List<Referral> referrals = referralRepository.findByReferredUserId(referredUserId);
        if (referrals.isEmpty()) {
            return List.of(new Item(kind, referredUserId, null, Status.SKIPPED, null, null,
                    "No referral recorded for this customer"));
        }
        List<Item> result = new ArrayList<>();
        for (Referral referral : referrals) {
            result.add(referral(actorUserId, referral, referredUserId, dryRun));
        }
        return result;
    }

    private Item referral(String actorUserId, Referral referral, String referredUserId, boolean dryRun) {
        String kind = WalletReplayConstants.KIND_REFERRAL_REWARD;
        String id = referral.getId();
        boolean agent = referral.getAgentUserId() != null;
        String key = agent ? WalletCreditService.activationKey(referredUserId) : WalletCreditService.referralRewardKey(id);
        if (referral.getRewardCredits() != null) {
            return new Item(kind, id, key, Status.SKIPPED, null, null,
                    "Already marked rewarded (" + referral.getRewardCredits() + ")");
        }
        if (!agent && referral.getReferrerProfileId() == null) {
            return new Item(kind, id, key, Status.SKIPPED, null, null, "No referrer to reward");
        }
        String call;
        if (agent) {
            call = "POST franchise ledger %s eventType=%s eventId=%s customer=%s agent=%s (the wallet no longer pays agent commission)".formatted(
                    FranchiseMatrimonyConstants.LEDGER_POSTINGS_PATH, MatrimonySalesConstants.ACTIVATION_EVENT_TYPE, key,
                    referredUserId, referral.getAgentUserId());
        } else {
            int credits = operationalSettingsService.customerReferralRewardCredits();
            if (credits <= 0) {
                return new Item(kind, id, key, Status.SKIPPED, null, null,
                        "Customer referral reward is switched off in Operational Settings");
            }
            BigDecimal amount = walletProperties.getReferralRewardAmount().multiply(BigDecimal.valueOf(credits));
            call = "POST %s referrerProfile=%s app=%s amount=%s referenceType=%s referenceId=%s".formatted(
                    WalletConstants.GRANTS_PATH, referral.getReferrerProfileId(), walletProperties.getAppCode(),
                    amount.toPlainString(), WalletConstants.REFERRAL_REFERENCE_TYPE, id);
        }
        if (dryRun) {
            return new Item(kind, id, key, Status.WOULD_POST, call, null, "dry run, nothing sent");
        }
        return send(actorUserId, kind, id, key, call, "", DomainEnums.AuditEntityType.USER,
                () -> {
                    Optional<ReferralRewardService.Paid> paid = referralRewardService.replay(actorUserId, referral);
                    return paid.isEmpty() ? NOTHING_OWED : paid.get().journal();
                });
    }

    private Item send(String actorUserId, String kind, String id, String key, String call, String caution,
                      DomainEnums.AuditEntityType entityType, Supplier<WalletJournal> action) {
        try {
            WalletJournal journal = action.get();
            if (journal == NOTHING_OWED) {
                return new Item(kind, id, key, Status.SKIPPED, call, null,
                        "Nothing owed (reward switched off or referrer gone)");
            }
            if (journal == null) {
                return new Item(kind, id, key, Status.POSTED, call, null,
                        caution + "No wallet journal was booked (an agent's activation commission goes to the franchise ledger; or no rule applied)");
            }
            if (journal.replayed()) {
                return new Item(kind, id, key, Status.ALREADY_POSTED, call, journal.journalId(),
                        caution + "The wallet already had this posting; nothing was added");
            }
            auditLogService.record(actorUserId, DomainEnums.AuditAction.WALLET_POSTING_REPLAYED, entityType, id,
                    WalletReplayConstants.AUDIT_DETAILS.formatted(kind, id, journal.journalId(), key));
            return new Item(kind, id, key, Status.POSTED, call, journal.journalId(), caution + "Posted");
        } catch (WalletRequestRejectedException e) {
            Status status = WalletReplayConstants.IDEMPOTENCY_CONFLICT.equals(e.getWalletErrorCode())
                    ? Status.CONFLICT : Status.FAILED;
            log.error("Wallet replay {} {} refused ({}), key {}", kind, id, e.getWalletErrorCode(), key);
            return new Item(kind, id, key, status, call, null, caution + e.getWalletErrorCode() + ": " + e.getMessage());
        } catch (RuntimeException e) {
            log.error("Wallet replay {} {} failed, key {}: {}", kind, id, key, e.toString());
            return new Item(kind, id, key, Status.FAILED, call, null, "Wallet unavailable or error: " + e.getMessage());
        }
    }
}
