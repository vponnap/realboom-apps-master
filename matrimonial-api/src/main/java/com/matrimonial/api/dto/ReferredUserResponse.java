package com.matrimonial.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReferredUserResponse {
    private String referredUserId;
    private String referredProfileId;
    private String referredProfileFullName;
    private Instant createdAt;
    /** Credits the referrer earned once this person was activated; null until then. */
    private Integer rewardCredits;
}
