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
public class FavoriteProfileResponse {
    private String profileId;
    private String fullName;
    private Instant favoritedAt;
    /** See SearchResultResponse.primaryPhotoId - same purpose, same gating. */
    private String primaryPhotoId;
}
