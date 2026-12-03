package com.railcab.franchise.adapter.in.web;



import com.railcab.franchise.common.money.NonNegativeMoney;
import com.railcab.franchise.common.money.Money;
import java.time.LocalDate;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Request payloads (inside the CommonRequestObject envelope) of the agent deal. */
public final class AgentDealRequests {

    private AgentDealRequests() {
    }

    /**
     * Sets the agent's deal. {@code rateBp} is the commission in basis points (1500 = 15%) and must be within the platform bounds.
     * {@code effectiveFrom} (ISO date) is optional: today for a first deal, otherwise at least the notice period from today.
     * The payout terms default to the platform settings; their amounts are {@code {code, value}} in the application's currency.
     */
    public record AgentDealRequest(@NotBlank String applicationCode, @NotNull @Min(0) @Max(10000) Integer rateBp, LocalDate effectiveFrom,
                                   @NonNegativeMoney Money minimumPayoutAmount,
                                   @NonNegativeMoney Money payoutFeeAmount,
                                   @Pattern(regexp = "(?i)DAILY|WEEKLY|FORTNIGHTLY|MONTHLY") String payoutCycle) {
    }
}
