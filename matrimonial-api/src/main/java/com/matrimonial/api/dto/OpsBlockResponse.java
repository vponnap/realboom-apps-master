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
public class OpsBlockResponse {
    private String id;
    private String blockerProfileId;
    private String blockerFullName;
    private String blockedProfileId;
    private String blockedFullName;
    private Instant createdAt;
}
