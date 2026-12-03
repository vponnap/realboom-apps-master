package com.railcab.franchise.config;

import java.math.RoundingMode;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import com.railcab.franchise.domain.CoreSettings;
import com.railcab.franchise.domain.commission.CommissionParty;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Safe defaults of the commercial model ({@code franchise.core.*}) and the payout switch ({@code franchise.payout.*}). They are
 * starting points only: fees, commission plans, referral plans and payout rules are data an administrator edits, not settings.
 * Nothing here is a rate; the one number that looks like one, the GST default, is only written into a new rule that names none.
 *
 * @param rewardOption               A_DAILY_POOL or B_PERCENT_OF_FARE (stored, not used until the reward is built)
 * @param unearnedCashbackParty      who gets unearned cashback when a plan names nobody
 * @param exclusiveTerritory         one franchise per city and vertical (stored, not used yet)
 * @param referralDefaultBasisPoints referral commission where no referral plan applies (0 = none)
 * @param insufficientBalance        BLOCK_GO_ONLINE or ALLOW_CAPPED_DUE (stored, not used until the wallet phase)
 * @param agentCapDefault            most agents when a fee schedule row names none
 * @param defaultGstRateBp           GST in basis points written into a new fee or plan that applies GST and names no rate
 * @param defaultRounding            rounding mode of a new commission plan that names none
 * @param agentShareMinBp            default lowest agent share for a plan with an agent line
 * @param agentShareMaxBp            default highest agent share for a plan with an agent line
 * @param payout                     the payout switch
 */
@Validated
@ConfigurationProperties(prefix = "franchise.core")
public record FranchiseCoreProperties(
        @DefaultValue("A_DAILY_POOL") @Pattern(regexp = "A_DAILY_POOL|B_PERCENT_OF_FARE") String rewardOption,
        @DefaultValue("PLATFORM") @NotNull CommissionParty unearnedCashbackParty,
        @DefaultValue("false") boolean exclusiveTerritory,
        @DefaultValue("0") @Min(0) @Max(10000) int referralDefaultBasisPoints,
        @DefaultValue("BLOCK_GO_ONLINE") @Pattern(regexp = "BLOCK_GO_ONLINE|ALLOW_CAPPED_DUE") String insufficientBalance,
        @DefaultValue("20") @Min(1) int agentCapDefault,
        @DefaultValue("1800") @Min(1) @Max(10000) int defaultGstRateBp,
        @DefaultValue("HALF_UP") @NotNull RoundingMode defaultRounding,
        @DefaultValue("1000") @Min(0) @Max(10000) int agentShareMinBp,
        @DefaultValue("2000") @Min(0) @Max(10000) int agentShareMaxBp) {

    /** Payout settings ({@code franchise.payout.*}). */
    @ConfigurationProperties(prefix = "franchise.payout")
    public record Payout(@DefaultValue("false") boolean disbursementEnabled) {
    }

    /**
     * @throws IllegalArgumentException at start-up when the bounds are the wrong way round or the rounding mode needs no rounding
     */
    public CoreSettings toSettings(boolean disbursementEnabled) {
        if (agentShareMinBp > agentShareMaxBp) {
            throw new IllegalArgumentException("franchise.core.agent-share-min-bp is above agent-share-max-bp");
        }
        if (defaultRounding == RoundingMode.UNNECESSARY || unearnedCashbackParty == CommissionParty.TAX) {
            throw new IllegalArgumentException("franchise.core.default-rounding or unearned-cashback-party is not usable");
        }
        return new CoreSettings(rewardOption, unearnedCashbackParty, exclusiveTerritory, referralDefaultBasisPoints, insufficientBalance,
                agentCapDefault, defaultGstRateBp, defaultRounding, agentShareMinBp, agentShareMaxBp, disbursementEnabled);
    }
}
