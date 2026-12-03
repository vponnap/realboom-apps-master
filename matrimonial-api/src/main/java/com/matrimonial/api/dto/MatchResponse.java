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
public class MatchResponse {
    private String profileId;
    private String fullName;
    private DomainEnums.Gender gender;
    private int age;
    private String city;
    private String state;
    private String community;
    private double score;
    /** See SearchResultResponse.primaryPhotoId - same purpose, same gating. */
    private String primaryPhotoId;
}
