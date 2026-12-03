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
public class BlockedProfileResponse {
    private String profileId;
    private String fullName;
    private Instant blockedAt;
}
