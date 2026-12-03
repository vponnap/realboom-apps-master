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
public class RmNoteResponse {
    private String id;
    private String profileId;
    private String opsUserId;
    private String opsUserEmail;
    private String note;
    private Instant createdAt;
}
