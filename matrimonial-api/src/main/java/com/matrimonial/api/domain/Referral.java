package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Referral {
    private String id;

    @NotBlank
    private String code;

    private String referrerProfileId;

    /** Set when the referrer is an agent rather than a customer profile (then referrerProfileId is null). */
    private String agentUserId;

    /** Credits the agent earned for this referral; null until the referred customer is activated. */
    private Integer rewardCredits;

    @NotBlank
    private String referredUserId;

    @NotNull
    private Instant createdAt;
}
