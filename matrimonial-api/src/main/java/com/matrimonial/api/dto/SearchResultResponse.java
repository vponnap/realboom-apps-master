package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SearchResultResponse {
    private String profileId;
    private String fullName;
    private DomainEnums.Gender gender;
    private int age;
    private String city;
    private String state;
    private String community;
    private DomainEnums.Diet diet;
    /** First photo of the profile, if it has any, so listing cards can show a real
     * image instead of a placeholder. Safe to expose: the bytes endpoint
     * (GET /api/v1/matrimony/profiles/{id}/photos/{photoId}) still applies its own
     * per-viewer gating - blurred until there is a mutual match. */
    private String primaryPhotoId;
}
