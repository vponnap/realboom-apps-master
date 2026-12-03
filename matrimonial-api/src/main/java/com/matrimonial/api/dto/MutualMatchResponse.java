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
public class MutualMatchResponse {
    private String id;
    private String otherProfileId;
    private String otherProfileFullName;

    /** Main photo of the matched profile, so the list shows a face. */
    private String otherProfilePrimaryPhotoId;
    private DomainEnums.MutualMatchStatus status;
    private Instant createdAt;
    private Instant unmatchedAt;
}
