package com.matrimonial.api.service.wallet;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.util.MoneyDefaults;
import com.matrimonial.api.config.WalletProperties;
import com.matrimonial.api.exception.InsufficientCreditsException;
import com.matrimonial.api.exception.WalletRequestRejectedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.function.Supplier;

/**
 * Everything matrimony does with credits goes through the RealBoom wallet (Rider_WalletService), the only source of
 * credits and debits for customers and agents. Matrimony keeps no credit counters of its own.
 *
 * <p>Spending: charge first (CONSUME, deterministic Idempotency-Key so a retry never double-charges), then grant the
 * benefit; if the benefit write fails after the charge, the charge is refunded (best effort, logged) and the
 * original failure is rethrown.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class WalletCreditService {

    private final WalletClient walletClient;
    private final WalletProperties properties;

    /**
     * Charges {@code userId} for {@code action}, then runs {@code benefit}.
     *
     * @param userId        UAM subject of the acting user (matrimony user id)
     * @param action        what is being paid for
     * @param referenceId   the business object (target profile id, receiver profile id ...), stored on the journal
     * @param discriminator what makes this charge unique for the user and action (part of the idempotency key)
     * @param benefit       the write that grants what was paid for
     * @throws InsufficientCreditsException when the wallet balance can not cover the price
     */
    public <T> T spend(String userId, CreditAction action, String referenceId, String discriminator,
                       Supplier<T> benefit) {
        String key = idempotencyKey(action, userId, discriminator);
        BigDecimal price = properties.priceOf(action);
        WalletJournal charge;
        try {
            charge = walletClient.consume(userId, Money.of(price, MoneyDefaults.currency()), action.referenceType(), referenceId, null, key);
        } catch (WalletRequestRejectedException e) {
            if (WalletConstants.INSUFFICIENT_BALANCE.equals(e.getWalletErrorCode())) {
                throw new InsufficientCreditsException();
            }
            throw e;
        }
        try {
            return benefit.get();
        } catch (RuntimeException failure) {
            refundQuietly(charge, price, key, action, userId);
            throw failure;
        }
    }

    /** @return {@code MATRIMONY:<ACTION>:<userId>:<discriminator>} */
    public static String idempotencyKey(CreditAction action, String userId, String discriminator) {
        return String.join(WalletConstants.KEY_SEPARATOR, WalletConstants.KEY_PREFIX, action.name(), userId,
                discriminator);
    }

    /** @return {@code MATRIMONY:REFERRAL:<referralId>}: the one key a customer referral reward is ever posted under */
    public static String referralRewardKey(String referralId) {
        return String.join(WalletConstants.KEY_SEPARATOR, WalletConstants.KEY_PREFIX,
                WalletConstants.REFERRAL_KEY_PART, referralId);
    }

    /** @return {@code MATRIMONY:ACTIVATION:<referredUserId>}: the one key an agent activation commission is posted under */
    public static String activationKey(String referredUserId) {
        return String.join(WalletConstants.KEY_SEPARATOR, WalletConstants.KEY_PREFIX,
                WalletConstants.ACTIVATION_KEY_PART, referredUserId);
    }

    /** Pays a customer referrer's reward as a wallet grant (idempotent per referral). */
    public WalletJournal grantReferralReward(String referrerUserId, String referralId, int rewardCredits) {
        BigDecimal amount = properties.getReferralRewardAmount().multiply(BigDecimal.valueOf(rewardCredits));
        String key = referralRewardKey(referralId);
        return walletClient.grant(referrerUserId, Money.of(amount, MoneyDefaults.currency()), WalletConstants.REFERRAL_REWARD_REASON,
                WalletConstants.REFERRAL_REFERENCE_TYPE, referralId, key);
    }

    /**
     * Links a customer an agent created to that agent in the wallet. Since 2026-11-09 the wallet ignores links unless its own agent
     * commission is switched on (it answers success as a no-op), and an agent's activation commission is a franchise plan event
     * (see {@code MatrimonyActivationCommissionService}); nothing calls this today.
     */
    public void linkAgentCreatedCustomer(String agentUserId, String customerUserId) {
        walletClient.linkAgent(customerUserId, agentUserId, WalletConstants.LINK_SOURCE_AGENT_CREATED);
    }

    private void refundQuietly(WalletJournal charge, BigDecimal price, String chargeKey, CreditAction action,
                               String userId) {
        if (charge == null || charge.journalId() == null) {
            log.error("Wallet charge {} for {} of user {} has no journal id; could not refund", chargeKey, action,
                    userId);
            return;
        }
        Money amount = charge.totalAmount() != null ? charge.totalAmount() : Money.of(price, MoneyDefaults.currency());
        String refundKey = chargeKey + WalletConstants.KEY_SEPARATOR + WalletConstants.REFUND_KEY_SUFFIX;
        try {
            walletClient.refund(charge.journalId(), amount, WalletConstants.BENEFIT_FAILED_REFUND_REASON, refundKey);
            log.warn("Refunded wallet journal {} ({} credits, {}) for user {}: the benefit could not be granted",
                    charge.journalId(), amount, action, userId);
        } catch (RuntimeException refundFailure) {
            log.error("REFUND FAILED: wallet journal {} ({} credits, {}) for user {} must be refunded by hand "
                            + "(idempotency key {}): {}", charge.journalId(), amount, action, userId, refundKey,
                    refundFailure.toString());
        }
    }
}
