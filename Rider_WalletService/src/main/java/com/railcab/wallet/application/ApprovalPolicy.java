package com.railcab.wallet.application;

import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Money;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * From what amount a manual grant, float top-up or adjustment needs a second person. Zero (the default) means no approval
 * is ever needed, so nothing changes until an organization chooses a threshold.
 */
@Component
public class ApprovalPolicy {

    private final Money fallback;
    private final com.railcab.configclient.ConfigClient config;

    /** Spring constructor: the property is the fallback; the live value from Rider_ConfigService is used when it is switched on. */
    @org.springframework.beans.factory.annotation.Autowired
    public ApprovalPolicy(@Value("${railcab.wallet.limits.approval-threshold:0}") BigDecimal threshold,
                          org.springframework.beans.factory.ObjectProvider<com.railcab.configclient.ConfigClient> config) {
        this(threshold, config.getIfAvailable());
    }

    /** A policy with a fixed threshold. */
    public ApprovalPolicy(BigDecimal threshold) {
        this(threshold, (com.railcab.configclient.ConfigClient) null);
    }

    private ApprovalPolicy(BigDecimal threshold, com.railcab.configclient.ConfigClient config) {
        this.fallback = Money.of(threshold == null ? BigDecimal.ZERO : threshold);
        this.config = config;
    }

    /** A policy that never asks for approval. */
    public static ApprovalPolicy disabled() {
        return new ApprovalPolicy(BigDecimal.ZERO);
    }

    public boolean enabled() {
        return threshold().isPositive();
    }

    /** The current threshold: the live value when Config is on and has one, else the property. */
    public Money threshold() {
        if (config == null) {
            return fallback;
        }
        BigDecimal live = config.getDecimal(com.railcab.wallet.config.WalletSettingKeys.APPROVAL_THRESHOLD, fallback.value());
        return live == null || live.signum() < 0 ? fallback : Money.of(live);
    }

    /** True when this amount needs approval. */
    public boolean requiresApproval(Money amount) {
        Money limit = threshold();
        return limit.isPositive() && !amount.lessThan(limit);
    }

    /** Refuses a direct posting that needs approval, telling the caller to ask for it instead. */
    public void requireDirectAllowed(Money amount) {
        if (requiresApproval(amount)) {
            throw new WalletDomainException(WalletErrorCode.APPROVAL_REQUIRED,
                    "An amount of " + threshold().value().toPlainString() + " or more needs a second person's approval");
        }
    }
}
