package com.matrimonial.api.service.referral;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.Referral;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.ReferralRepository;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.service.ops.AuditLogService;
import com.matrimonial.api.service.sales.MatrimonyActivationCommissionService;
import com.matrimonial.api.service.wallet.WalletCreditService;
import com.matrimonial.api.service.wallet.WalletJournal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Pays referral rewards when Ops activates the referred customer - never at registration, since an unpaid
 * sign-up has earned nobody anything. All value moves in the RealBoom wallet (Rider_WalletService):
 *
 *   - an agent referral posts one {@code MATRIMONY_ACTIVATION} event to the franchise service's commission ledger, whose plan
 *     pays the agent (event id {@code MATRIMONY:ACTIVATION:<referredUserId>}, {@link MatrimonyActivationCommissionService}); the
 *     wallet no longer pays agent commission (owner decision 2026-11-09). While that is switched off the referral stays open;
 *     when nothing is owed for the customer (no franchise, no paid fee) it is marked rewarded with 0;
 *   - a referring customer gets a wallet grant of Operational Settings' customer reward credits times
 *     {@code app.wallet.referral-reward-amount} (idempotency key {@code MATRIMONY:REFERRAL:<referralId>}); zero switches
 *     it off.
 *
 * Idempotent: a referral that already carries a reward is skipped, and the wallet keys make a repeated call pay
 * once. This service has no outbox, so the wallet is called synchronously; a referral is only marked rewarded after
 * the wallet accepted it, and a failure is logged at ERROR with the key so it can be replayed safely.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ReferralRewardService {

    private final ReferralRepository referralRepository;
    private final ProfileRepository profileRepository;
    private final OperationalSettingsService operationalSettingsService;
    private final WalletCreditService walletCreditService;
    private final MatrimonyActivationCommissionService activationCommission;
    private final AuditLogService auditLogService;

    /** Rewards every unrewarded referral of the activated customer; returns the commission paid to agents (for the audit note). */
    public int rewardFor(String actorUserId, String referredUserId) {
        int agentCredits = 0;
        for (Referral referral : referralRepository.findByReferredUserId(referredUserId)) {
            if (referral.getRewardCredits() != null) {
                continue;
            }
            try {
                if (referral.getAgentUserId() != null) {
                    agentCredits += rewardAgent(actorUserId, referral, referredUserId).map(Paid::credits).orElse(0);
                } else if (referral.getReferrerProfileId() != null) {
                    rewardCustomer(actorUserId, referral, referredUserId);
                }
            } catch (RuntimeException e) {
                log.error("REFERRAL REWARD NOT DELIVERED: referral {} (referred user {}) was not rewarded in the wallet "
                        + "and stays unrewarded; replay is safe (idempotency keys MATRIMONY:REFERRAL:{} / "
                        + "MATRIMONY:ACTIVATION:{}): {}", referral.getId(), referredUserId, referral.getId(),
                        referredUserId, e.toString());
            }
        }
        return agentCredits;
    }

    /**
     * Posts the agent's activation commission to the franchise ledger. The amount is the plan's and not known here, so the
     * referral records 0 credits; a failure propagates and leaves the referral unrewarded.
     *
     * @return the outcome, or empty when the activation commission is switched off (the referral stays open)
     */
    private Optional<Paid> rewardAgent(String actorUserId, Referral referral, String referredUserId) {
        MatrimonyActivationCommissionService.Outcome outcome = activationCommission.post(referral.getAgentUserId(), referredUserId);
        if (outcome == MatrimonyActivationCommissionService.Outcome.OFF) {
            return Optional.empty();
        }
        referral.setRewardCredits(0);
        referralRepository.save(referral);
        auditAgent(actorUserId, referral.getAgentUserId(), referredUserId, outcome);
        return Optional.of(new Paid(0, null));
    }

    /**
     * Replay of one referral: the same path as {@link #rewardFor} (same wallet calls and keys, marks the referral rewarded
     * and audits it) but failures propagate and the wallet's answer is returned.
     *
     * @return the outcome, or empty when nothing is owed (already rewarded, reward switched off, no referrer)
     */
    public Optional<Paid> replay(String actorUserId, Referral referral) {
        if (referral.getRewardCredits() != null) {
            return Optional.empty();
        }
        if (referral.getAgentUserId() != null) {
            return rewardAgent(actorUserId, referral, referral.getReferredUserId());
        }
        if (referral.getReferrerProfileId() == null) {
            return Optional.empty();
        }
        return rewardCustomer(actorUserId, referral, referral.getReferredUserId());
    }

    /** What a reward came to: the credits recorded on the referral and the wallet journal (null for an agent: the franchise ledger pays it). */
    public record Paid(int credits, WalletJournal journal) {
    }

    private Optional<Paid> rewardCustomer(String actorUserId, Referral referral, String referredUserId) {
        int credits = operationalSettingsService.customerReferralRewardCredits();
        if (credits <= 0) {
            return Optional.empty(); // switched off: leave unrewarded, so turning it on later still pays out on a future activation only
        }
        Optional<String> referrerUserId = profileRepository.findById(referral.getReferrerProfileId())
                .map(Profile::getUserId);
        if (referrerUserId.isEmpty()) {
            log.warn("Referral {}: referrer profile {} no longer exists, no reward paid", referral.getId(),
                    referral.getReferrerProfileId());
            return Optional.empty();
        }
        WalletJournal grant = walletCreditService.grantReferralReward(referrerUserId.get(), referral.getId(), credits);
        referral.setRewardCredits(credits);
        referralRepository.save(referral);
        int granted = grant == null || grant.totalAmount() == null ? credits : grant.totalAmount().value().intValue();
        audit(actorUserId, referral.getReferrerProfileId(), "customer", granted, referredUserId);
        return Optional.of(new Paid(granted, grant));
    }

    private void auditAgent(String actorUserId, String agentUserId, String referredUserId,
                            MatrimonyActivationCommissionService.Outcome outcome) {
        auditLogService.record(actorUserId, DomainEnums.AuditAction.AGENT_REFERRAL_REWARDED,
                DomainEnums.AuditEntityType.USER, agentUserId,
                "Activation commission for referral %s: %s (franchise commission plan)".formatted(referredUserId, outcome));
        log.info("agent {} activation commission for referral {}: {}", agentUserId, referredUserId, outcome);
    }

    private void audit(String actorUserId, String recipientId, String kind, int credits, String referredUserId) {
        auditLogService.record(actorUserId, DomainEnums.AuditAction.AGENT_REFERRAL_REWARDED,
                DomainEnums.AuditEntityType.USER, recipientId,
                "%d wallet credits to %s for activated referral %s".formatted(credits, kind, referredUserId));
        log.info("{} {} earned {} wallet credits for referral {}", kind, recipientId, credits, referredUserId);
    }
}
