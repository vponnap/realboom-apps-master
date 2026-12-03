package com.matrimonial.api.config;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.EnumSet;
import java.util.Set;

/**
 * How a customer an agent (or other staff member) adds is paid for and approved. Everything here is a deployment setting
 * so the flow can change without a code change: start with cash only and no approval, then add modes or switch approval on.
 */
@Data
@Validated
@ConfigurationProperties(prefix = "app.agent-onboarding")
public class AgentOnboardingProperties {

    /**
     * Whether a customer added with a collected fee still waits for Ops to confirm the money before the account is
     * activated. Off by default: the agent's consent that they collected the fee activates the customer straight away.
     * When on, the customer stays PENDING_ACTIVATION in the Ops queue, exactly like a self-registered customer.
     */
    private boolean approvalRequired = false;

    /** Whether the agent must tick the consent that they collected the amount shown for the chosen plan. */
    private boolean consentRequired = true;

    /** Whether a plan must be chosen when a fee is collected. Off: the configured onboarding fee applies when no plan is given. */
    private boolean planRequired = false;

    /**
     * Whether a profile an agent adds still waits in the Profile Review queue before other members can see it. Off by
     * default: the agent vouches for the customer, so the profile is approved when it is created. Self-registered profiles
     * are unaffected and keep their own review.
     */
    private boolean profileReviewRequired = false;

    /** The offline modes an agent may record. Cash first; add UPI, BANK_TRANSFER and so on as they are needed. */
    @NotEmpty
    private Set<DomainEnums.OfflinePaymentMode> offlinePaymentModes = EnumSet.of(DomainEnums.OfflinePaymentMode.CASH);
}
