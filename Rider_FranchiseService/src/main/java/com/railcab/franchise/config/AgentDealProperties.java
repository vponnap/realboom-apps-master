package com.railcab.franchise.config;

import java.math.BigDecimal;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import com.railcab.franchise.domain.deal.AgentDealSettings;
import com.railcab.franchise.domain.deal.PayoutCycle;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Platform rules of agent deals ({@code franchise.agent-deal.*}): rate bounds (default 10% to 20%), notice before a change starts
 * (default 7 days) and the payout terms used when an owner names none (no minimum, no fee, monthly).
 */
@Validated
@ConfigurationProperties(prefix = "franchise.agent-deal")
public record AgentDealProperties(
        @DefaultValue("1000") @Min(0) @Max(10000) int minRateBp,
        @DefaultValue("2000") @Min(0) @Max(10000) int maxRateBp,
        @DefaultValue("7") @Min(0) @Max(365) int noticeDays,
        @DefaultValue("0") @DecimalMin("0") BigDecimal defaultMinimumPayout,
        @DefaultValue("0") @DecimalMin("0") BigDecimal defaultPayoutFee,
        @DefaultValue("MONTHLY") @NotNull PayoutCycle defaultPayoutCycle) {

    /** @throws IllegalArgumentException at start-up when the bounds are the wrong way round */
    public AgentDealSettings toSettings() {
        if (minRateBp > maxRateBp) {
            throw new IllegalArgumentException("franchise.agent-deal.min-rate-bp is above max-rate-bp");
        }
        return new AgentDealSettings(minRateBp, maxRateBp, noticeDays, defaultMinimumPayout, defaultPayoutFee, defaultPayoutCycle);
    }
}
