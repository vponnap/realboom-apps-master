package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SuccessStoryResponse {
    private String id;
    private String submitterProfileId;
    private String submitterFullName;
    private String partnerProfileId;
    private String partnerFullName;
    private String title;
    private String story;
    private DomainEnums.ReviewStatus status;
    private Instant createdAt;
    private String reviewerUserId;
    private Instant reviewedAt;
    private String reviewNotes;
}
