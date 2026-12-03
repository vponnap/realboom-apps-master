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
public class RmAssignmentResponse {
    private String profileId;
    private String profileFullName;
    private String opsUserId;
    private String opsUserEmail;
    private Instant assignedAt;
    private Instant updatedAt;
}
