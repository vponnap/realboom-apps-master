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
public class ProfileViewerResponse {
    private String profileId;
    private String fullName;

    /** First photo of the viewer's profile, so the list can show a face - same
     *  field and same meaning as FavoriteProfileResponse.primaryPhotoId. */
    private String primaryPhotoId;

    private Instant viewedAt;
}
